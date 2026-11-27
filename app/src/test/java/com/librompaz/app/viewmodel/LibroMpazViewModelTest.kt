package com.librompaz.app.viewmodel

import android.app.Application
import com.librompaz.app.data.MockData
import com.librompaz.app.data.remote.ApiResult
import com.librompaz.app.data.remote.MENSAJE_SESION_EXPIRADA
import com.librompaz.app.data.repository.MENSAJE_CREDENCIALES
import com.librompaz.app.data.repository.PreferenciaModoPersistente
import com.librompaz.app.data.repository.ResultadoLogin
import com.librompaz.app.domain.MENSAJE_EVALUACION_INEXISTENTE
import com.librompaz.app.domain.MENSAJE_LISTA_ASISTENCIA
import com.librompaz.app.domain.MENSAJE_OA_AJENOS
import com.librompaz.app.domain.MENSAJE_SESION_DUPLICADA
import com.librompaz.app.domain.PoliticaAcceso
import com.librompaz.app.domain.calcularAnotacionesIntervencion
import com.librompaz.app.domain.calcularDesfases
import com.librompaz.app.domain.calcularInasistenciasReiteradas
import com.librompaz.app.domain.calcularOasTrabajados
import com.librompaz.app.domain.calcularPorcentajesPorCurso
import com.librompaz.app.domain.calcularResumenPorCurso
import com.librompaz.app.domain.idAsistencia
import com.librompaz.app.domain.ultimaFechaPorOa
import com.librompaz.app.model.EstadoAsistencia
import com.librompaz.app.model.Evaluacion
import com.librompaz.app.model.Perfil
import com.librompaz.app.model.RegistroAsistencia
import com.librompaz.app.model.TipoAnotacion
import com.librompaz.app.testing.AlmacenModoFalso
import com.librompaz.app.testing.FuenteEnMemoria
import com.librompaz.app.util.hoy
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.booleans.shouldBeFalse
import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.maps.shouldBeEmpty
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.types.shouldBeInstanceOf
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain

/**
 * Pruebas unitarias del ViewModel (Kotest, estilo DescribeSpec), en MODO LOCAL y sin Android real:
 *  - La fuente de datos es [FuenteEnMemoria] (datos de MockData, sin Room ni red), inyectada por el
 *    constructor interno del ViewModel.
 *  - La Application es un mock de MockK (solo se usa en el modo servidor, que está pendiente).
 *  - Dispatchers.Main se reemplaza por un despachador de pruebas: viewModelScope corre en el mismo hilo,
 *    así cada acción termina antes de revisar el resultado.
 *
 * Se verifica lo que decide el ViewModel: validaciones, control de acceso por rol (RF-02, RN-03),
 * mensajes al usuario, qué le pide al repositorio y los estados derivados que muestran las pantallas.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class LibroMpazViewModelTest : DescribeSpec({

    beforeTest { Dispatchers.setMain(UnconfinedTestDispatcher()) }
    afterTest { Dispatchers.resetMain() }

    describe("arranque") {
        it("conserva el constructor público (Application) que usa viewModel() en AppNavigation") {
            // AndroidViewModelFactory crea el ViewModel por reflexión buscando exactamente este constructor.
            LibroMpazViewModel::class.java.getConstructor(Application::class.java).shouldNotBeNull()
        }

        it("prepara la base de datos y marca los datos como listos") {
            val fuente = FuenteEnMemoria()
            val vm = crearVm(fuente)
            fuente.llamadas shouldContain "poblarSiVacia"
            vm.datosListos.value.shouldBeTrue()
        }

        it("si no puede preparar la base, lo avisa en el login sin cerrar la app") {
            val fuente = FuenteEnMemoria().apply { errorAlPoblar = IllegalStateException("disco lleno") }
            val vm = crearVm(fuente)
            vm.login.value.errores.general shouldBe "No se pudo preparar la base de datos."
            vm.datosListos.value.shouldBeTrue()
        }
    }

    describe("login (RF-01)") {
        it("con campos vacíos muestra los errores y no consulta al repositorio") {
            val fuente = FuenteEnMemoria()
            val vm = crearVm(fuente)
            vm.ingresar { }
            vm.login.value.errores.usuario.shouldNotBeNull()
            vm.login.value.errores.clave.shouldNotBeNull()
            fuente.llamadas shouldNotContain "ingresar"
        }

        it("al escribir se limpia el error del campo") {
            val vm = crearVm()
            vm.ingresar { }
            vm.onUsuarioChange("docente.mat@libromp.cl")
            vm.onClaveChange("docente123")
            vm.login.value.errores.usuario.shouldBeNull()
            vm.login.value.errores.clave.shouldBeNull()
        }

        it("con credenciales correctas deja al usuario activo, limpia la clave y navega según el perfil") {
            val vm = crearVm()
            vm.entrarComo(DOCENTE_MAT) shouldBe Perfil.DOCENTE
            vm.usuarioActivo.value?.id shouldBe "U1"
            vm.login.value shouldBe LoginUiState()
        }

        it("con clave incorrecta muestra un mensaje genérico (RN-01) y no abre sesión") {
            val vm = crearVm()
            vm.entrarComo(DOCENTE_MAT.first to "otra-clave").shouldBeNull()
            vm.login.value.errores.general shouldBe MENSAJE_CREDENCIALES
            vm.login.value.ingresando.shouldBeFalse()
            vm.usuarioActivo.value.shouldBeNull()
        }

        it("si falta la integración con el servidor, sugiere el modo local en vez de cerrarse") {
            val fuente = FuenteEnMemoria().apply { errorLogin = NotImplementedError("E3-9") }
            val vm = crearVm(fuente)
            vm.entrarComo(DOCENTE_MAT).shouldBeNull()
            vm.login.value.errores.general.shouldNotBeNull() shouldContain "Usa el modo local"
        }

        it("si el repositorio falla, muestra un error genérico") {
            val fuente = FuenteEnMemoria().apply { errorLogin = IllegalStateException("Room") }
            val vm = crearVm(fuente)
            vm.entrarComo(DOCENTE_MAT).shouldBeNull()
            vm.login.value.errores.general shouldBe "No se pudo ingresar. Intenta nuevamente."
        }

        it("sin servidor pero con credenciales conocidas entra y marca el estado sin conexión") {
            val fuente = FuenteEnMemoria().apply {
                resultadoLogin = ResultadoLogin.SinConexion(MockData.usuarios.first(), "Servidor no disponible.")
            }
            val vm = crearVm(fuente)
            vm.entrarComo(DOCENTE_MAT) shouldBe Perfil.DOCENTE
            val estado = vm.estadoSync.value.shouldBeInstanceOf<EstadoSincronizacion.SinConexion>()
            estado.mensaje shouldContain "Servidor no disponible."
        }

        it("sin servidor y sin ingreso previo no entra y sugiere activar el modo local") {
            val fuente = FuenteEnMemoria().apply { resultadoLogin = ResultadoLogin.NoDisponible("Sin conexión.") }
            val vm = crearVm(fuente)
            vm.entrarComo(DOCENTE_MAT).shouldBeNull()
            vm.login.value.errores.general.shouldNotBeNull() shouldContain "activa el modo local"
        }

        it("cerrar sesión borra el usuario activo y avisa al repositorio") {
            val fuente = FuenteEnMemoria()
            val vm = crearVm(fuente)
            vm.entrarComo(DOCENTE_MAT)
            vm.logout()
            vm.usuarioActivo.value.shouldBeNull()
            fuente.llamadas shouldContain "retirarToken"
            fuente.llamadas shouldContain "cerrarSesionRemota"
        }
    }

    describe("alcance por rol (RF-02)") {
        it("un docente ve solo sus cargas") {
            val vm = crearVm()
            vm.entrarComo(DOCENTE_MAT)
            vm.misCargas.value.map { it.id } shouldContainExactly listOf("CD1", "CD2")
        }

        it("un perfil que no es docente no tiene cargas") {
            val vm = crearVm()
            vm.entrarComo(UTP)
            vm.misCargas.value.shouldBeEmpty()
        }
    }

    describe("datos de referencia y selección") {
        it("busca cursos, asignaturas, estudiantes y OA por id") {
            val vm = crearVm()
            vm.cursoPorId("C3A")?.nombre shouldBe "3° Básico A"
            vm.asignaturaPorId("MAT")?.nombre shouldBe "Matemática"
            vm.estudiantePorId("E3A-1")?.cursoId shouldBe "C3A"
            vm.estudiantesDelCurso("C4A").size shouldBe 6
            vm.objetivosDe("MAT").size shouldBe 3
            vm.cursoPorId("NO-EXISTE").shouldBeNull()
        }

        it("seleccionar un curso guarda la selección y borra el aviso anterior") {
            val vm = crearVm()
            vm.guardarAsistencia("C3A", "2026-10-02", presentes("C3A")) { }   // sin sesión: deja un aviso
            vm.aviso.value.shouldNotBeNull()
            vm.seleccionarCurso("C3A", "MAT")
            vm.cursoSeleccionadoId.value shouldBe "C3A"
            vm.asignaturaSeleccionadaId.value shouldBe "MAT"
            vm.aviso.value.shouldBeNull()
        }
    }

    describe("asistencia (RF-03, RF-04, RF-05)") {
        it("sin sesión no guarda y pide iniciar sesión") {
            val fuente = FuenteEnMemoria()
            val vm = crearVm(fuente)
            vm.guardarAsistencia("C3A", "2026-10-02", presentes("C3A")) { }
            vm.aviso.value?.texto shouldBe PoliticaAcceso.MENSAJE_SIN_SESION
            fuente.llamadas shouldNotContain "guardarAsistencia"
        }

        it("el docente del curso guarda la asistencia, se avisa el éxito y se ejecuta alTerminar") {
            val fuente = FuenteEnMemoria()
            val vm = crearVm(fuente)
            vm.entrarComo(DOCENTE_MAT)
            var terminado = false
            vm.guardarAsistencia("C3A", "2026-10-02", presentes("C3A")) { terminado = true }
            fuente.llamadas shouldContain "guardarAsistencia"
            fuente.ultimaAsistencia shouldBe presentes("C3A")
            fuente.ultimoDetalle shouldBe "Asistencia 3° Básico A, 2026-10-02"
            vm.aviso.value shouldBe Aviso("Asistencia del 2026-10-02 guardada.", esError = false, numero = 1)
            terminado.shouldBeTrue()
            vm.guardando.value.shouldBeFalse()
        }

        it("un docente sin carga en el curso no puede pasar asistencia (RN-03)") {
            val fuente = FuenteEnMemoria()
            val vm = crearVm(fuente)
            vm.entrarComo(DOCENTE_LEN)   // solo tiene 4° Básico A
            vm.guardarAsistencia("C3A", "2026-10-02", presentes("C3A")) { }
            vm.aviso.value?.texto shouldBe PoliticaAcceso.MENSAJE_SIN_CARGA
            vm.aviso.value?.esError shouldBe true
            fuente.llamadas shouldNotContain "guardarAsistencia"
        }

        it("UTP no tiene permiso para pasar asistencia") {
            val vm = crearVm()
            vm.entrarComo(UTP)
            vm.guardarAsistencia("C3A", "2026-10-02", presentes("C3A")) { }
            vm.aviso.value?.texto shouldBe PoliticaAcceso.MENSAJE_SIN_PERMISO
        }

        it("Inspectoría puede pasar asistencia en cualquier curso") {
            val fuente = FuenteEnMemoria()
            val vm = crearVm(fuente)
            vm.entrarComo(INSPECTORIA)
            vm.guardarAsistencia("C4A", "2026-10-02", presentes("C4A")) { }
            fuente.llamadas shouldContain "guardarAsistencia"
        }

        it("rechaza un curso inexistente, una fecha futura y una lista que no es del curso") {
            val fuente = FuenteEnMemoria()
            val vm = crearVm(fuente)
            vm.entrarComo(INSPECTORIA)

            vm.guardarAsistencia("C9Z", "2026-10-02", emptyMap()) { }
            vm.aviso.value?.texto shouldBe "El curso no existe."

            vm.guardarAsistencia("C3A", "2099-01-01", presentes("C3A")) { }
            vm.aviso.value?.texto shouldBe "La fecha no puede ser futura"

            vm.guardarAsistencia("C3A", "2026-10-02", presentes("C4A")) { }
            vm.aviso.value?.texto shouldBe MENSAJE_LISTA_ASISTENCIA

            fuente.llamadas shouldNotContain "guardarAsistencia"
        }

        it("muestra la asistencia guardada solo a quien tiene permiso sobre el curso") {
            val vm = crearVm()
            vm.entrarComo(DOCENTE_MAT)
            vm.asistenciaGuardada("C3A", "2026-10-01") shouldBe mapOf(
                "E3A-1" to EstadoAsistencia.PRESENTE,
                "E3A-2" to EstadoAsistencia.AUSENTE,
                "E3A-3" to EstadoAsistencia.ATRASADO
            )
            vm.logout()
            vm.entrarComo(DOCENTE_LEN)
            vm.asistenciaGuardada("C3A", "2026-10-01").shouldBeEmpty()
        }

        it("valida la fecha de asistencia") {
            val vm = crearVm()
            vm.validarFechaAsistencia("2026-10-02").shouldBeNull()
            vm.validarFechaAsistencia("02/10/2026") shouldBe "Usa el formato AAAA-MM-DD"
        }

        it("calcula el porcentaje por curso y las alertas de inasistencia, y se actualiza solo") {
            val fuente = FuenteEnMemoria()
            val vm = crearVm(fuente)
            vm.porcentajesAsistencia.value shouldBe calcularPorcentajesPorCurso(MockData.asistencias)
            vm.alertasInasistencia.value shouldBe
                calcularInasistenciasReiteradas(MockData.asistencias, MockData.estudiantes)

            val nuevas = MockData.asistencias + RegistroAsistencia(
                idAsistencia("E4A-1", "2026-10-01"), "E4A-1", "C4A", "2026-10-01",
                EstadoAsistencia.PRESENTE, "Inspectoría (demo)", "2026-10-01 08:00:00"
            )
            fuente.asistenciasFlujo.value = nuevas
            vm.porcentajesAsistencia.value["C4A"] shouldBe 100
        }
    }

    describe("guardado y mensajes de resultado") {
        it("si el servidor rechaza la operación, muestra su mensaje y no ejecuta alTerminar") {
            val fuente = FuenteEnMemoria().apply { resultadoEscritura = ApiResult.Error("Regla de negocio", 409) }
            val vm = crearVm(fuente)
            vm.entrarComo(DOCENTE_MAT)
            var terminado = false
            vm.guardarAsistencia("C3A", "2026-10-02", presentes("C3A")) { terminado = true }
            vm.aviso.value?.texto shouldBe "Regla de negocio"
            vm.aviso.value?.esError shouldBe true
            terminado.shouldBeFalse()
        }

        it("si la sesión venció (401), la cierra y lo explica en el login") {
            val fuente = FuenteEnMemoria().apply { resultadoEscritura = ApiResult.Error("No autorizado", 401) }
            val vm = crearVm(fuente)
            vm.entrarComo(DOCENTE_MAT)
            vm.guardarAsistencia("C3A", "2026-10-02", presentes("C3A")) { }
            vm.usuarioActivo.value.shouldBeNull()
            vm.login.value.errores.general shouldBe MENSAJE_SESION_EXPIRADA
        }

        it("sin conexión avisa y marca el estado de sincronización") {
            val fuente = FuenteEnMemoria().apply { resultadoEscritura = ApiResult.SinConexion("Sin conexión.") }
            val vm = crearVm(fuente)
            vm.entrarComo(DOCENTE_MAT)
            vm.guardarAsistencia("C3A", "2026-10-02", presentes("C3A")) { }
            vm.aviso.value?.texto shouldBe "Sin conexión."
            vm.estadoSync.value shouldBe EstadoSincronizacion.SinConexion("Sin conexión.")
        }

        it("si la base falla, avisa en vez de cerrar la app") {
            val fuente = FuenteEnMemoria().apply { errorEscritura = IllegalStateException("Room") }
            val vm = crearVm(fuente)
            vm.entrarComo(DOCENTE_MAT)
            vm.guardarAsistencia("C3A", "2026-10-02", presentes("C3A")) { }
            vm.aviso.value?.texto shouldBe "No se pudo guardar. Intenta nuevamente."
            vm.guardando.value.shouldBeFalse()
        }

        it("mientras guarda, ignora un segundo toque del botón") {
            val pausa = CompletableDeferred<Unit>()
            val fuente = FuenteEnMemoria().apply { pausaEscritura = pausa }
            val vm = crearVm(fuente)
            vm.entrarComo(DOCENTE_MAT)
            vm.guardarAsistencia("C3A", "2026-10-02", presentes("C3A")) { }
            vm.guardando.value.shouldBeTrue()
            vm.guardarAsistencia("C3A", "2026-10-02", presentes("C3A")) { }
            fuente.llamadas.count { it == "guardarAsistencia" } shouldBe 1
            pausa.complete(Unit)
            vm.guardando.value.shouldBeFalse()
        }

        it("cada aviso tiene un número distinto y se puede descartar") {
            val vm = crearVm()
            vm.guardarAsistencia("C3A", "2026-10-02", presentes("C3A")) { }
            val primero = vm.aviso.value.shouldNotBeNull()
            vm.guardarAsistencia("C3A", "2026-10-02", presentes("C3A")) { }
            vm.aviso.value?.numero shouldBe primero.numero + 1
            vm.descartarAviso()
            vm.aviso.value.shouldBeNull()
        }
    }

    describe("registro de clase y cobertura curricular (RF-06, RF-07)") {
        it("el docente registra una clase válida con sus OA") {
            val fuente = FuenteEnMemoria()
            val vm = crearVm(fuente)
            vm.entrarComo(DOCENTE_MAT)
            val errores = vm.guardarSesion("C3A", "MAT", "2026-10-02", " Bloque 2 ", listOf("OA-MAT-2"), "Lectura de números") { }
            errores.hayErrores.shouldBeFalse()
            fuente.llamadas shouldContain "guardarSesion"
            fuente.ultimoDetalle shouldBe "Sesión de clase 3° Básico A, Matemática, 2026-10-02 Bloque 2"
        }

        it("devuelve los errores de cada campo y no guarda") {
            val fuente = FuenteEnMemoria()
            val vm = crearVm(fuente)
            vm.entrarComo(DOCENTE_MAT)
            val vacia = vm.guardarSesion("C3A", "MAT", "", "", emptyList(), "") { }
            vacia.fecha.shouldNotBeNull()
            vacia.bloque.shouldNotBeNull()
            vacia.objetivos.shouldNotBeNull()
            vacia.contenido.shouldNotBeNull()

            vm.guardarSesion("C3A", "MAT", "2026-10-01", "bloque 1", listOf("OA-MAT-1"), "Repaso") { }.bloque shouldBe
                MENSAJE_SESION_DUPLICADA
            vm.guardarSesion("C3A", "MAT", "2026-10-02", "Bloque 3", listOf("OA-LEN-1"), "Repaso") { }.objetivos shouldBe
                MENSAJE_OA_AJENOS
            fuente.llamadas shouldNotContain "guardarSesion"
        }

        it("UTP no puede registrar clases (solo lectura)") {
            val fuente = FuenteEnMemoria()
            val vm = crearVm(fuente)
            vm.entrarComo(UTP)
            vm.guardarSesion("C3A", "MAT", "2026-10-02", "Bloque 2", listOf("OA-MAT-2"), "Lectura") { }.hayErrores.shouldBeFalse()
            vm.aviso.value?.texto shouldBe PoliticaAcceso.MENSAJE_SIN_PERMISO
            fuente.llamadas shouldNotContain "guardarSesion"
        }

        it("sin sesión no registra la clase") {
            val vm = crearVm()
            vm.guardarSesion("C3A", "MAT", "2026-10-02", "Bloque 2", listOf("OA-MAT-2"), "Lectura") { }
            vm.aviso.value?.texto shouldBe PoliticaAcceso.MENSAJE_SIN_SESION
        }

        it("UTP ve los OA trabajados y la última fecha de cada uno") {
            val vm = crearVm()
            vm.sesionesDe("C3A", "MAT").map { it.id } shouldBe listOf("S1")
            vm.oasTrabajados("C3A", "MAT") shouldBe calcularOasTrabajados(MockData.sesiones, "C3A", "MAT")
            vm.ultimaFechaOa("C3A", "MAT") shouldBe ultimaFechaPorOa(MockData.sesiones, "C3A", "MAT")
        }
    }

    describe("calificaciones (RF-08, RF-09)") {
        it("el docente crea una evaluación") {
            val fuente = FuenteEnMemoria()
            val vm = crearVm(fuente)
            vm.entrarComo(DOCENTE_MAT)
            vm.crearEvaluacion("C3A", "MAT", "  Control 2 ", "2026-10-10") { }.hayErrores.shouldBeFalse()
            fuente.llamadas shouldContain "crearEvaluacion"
            vm.aviso.value?.texto shouldBe "Evaluación \"Control 2\" creada. Elígela para ingresar las notas."
        }

        it("no repite el nombre de una evaluación en la misma fecha") {
            val fuente = FuenteEnMemoria()
            val vm = crearVm(fuente)
            vm.entrarComo(DOCENTE_MAT)
            vm.crearEvaluacion("C3A", "MAT", "prueba unidad 1 (ejemplo)", "2026-09-25") { }.hayErrores.shouldBeTrue()
            fuente.llamadas shouldNotContain "crearEvaluacion"
        }

        it("un docente sin esa carga no puede crear evaluaciones") {
            val vm = crearVm()
            vm.entrarComo(DOCENTE_LEN)
            vm.crearEvaluacion("C3A", "MAT", "Control 2", "2026-10-10") { }
            vm.aviso.value?.texto shouldBe PoliticaAcceso.MENSAJE_SIN_CARGA
        }

        it("sin sesión no crea la evaluación") {
            val vm = crearVm()
            vm.crearEvaluacion("C3A", "MAT", "Control 2", "2026-10-10") { }
            vm.aviso.value?.texto shouldBe PoliticaAcceso.MENSAJE_SIN_SESION
        }

        it("guarda las notas válidas y elimina las que se dejaron en blanco") {
            val fuente = FuenteEnMemoria()
            val vm = crearVm(fuente)
            vm.entrarComo(DOCENTE_MAT)
            // EV1 ya tenía nota de E3A-1 y E3A-2: E3A-2 se deja en blanco, E3A-3 recibe nota nueva.
            vm.guardarCalificaciones("EV1", mapOf("E3A-1" to "6,5", "E3A-2" to "", "E3A-3" to "5.0")) { }
            fuente.ultimasNotas shouldBe mapOf("E3A-1" to 6.5, "E3A-3" to 5.0)
            fuente.ultimoSinNota shouldBe listOf("E3A-2")
            vm.aviso.value?.texto shouldBe "Notas guardadas correctamente."
        }

        it("no guarda nada si hay una nota fuera de rango o de un estudiante ajeno (RN-04, RN-08)") {
            val fuente = FuenteEnMemoria()
            val vm = crearVm(fuente)
            vm.entrarComo(DOCENTE_MAT)
            vm.guardarCalificaciones("EV1", mapOf("E3A-1" to "8,0")) { }
            vm.aviso.value?.texto shouldBe "Revisa las notas marcadas: no se guardó nada."
            vm.guardarCalificaciones("EV1", mapOf("E4A-1" to "5,0")) { }
            vm.aviso.value?.esError shouldBe true
            fuente.llamadas shouldNotContain "guardarCalificaciones"
        }

        it("pide al menos una nota cuando la evaluación no tiene ninguna") {
            val fuente = FuenteEnMemoria()
            fuente.evaluacionesFlujo.value = MockData.evaluaciones + Evaluacion("EV9", "C3A", "MAT", "Control 3", "2026-10-15")
            val vm = crearVm(fuente)
            vm.entrarComo(DOCENTE_MAT)
            vm.guardarCalificaciones("EV9", mapOf("E3A-1" to "")) { }
            vm.aviso.value?.texto shouldBe "Escribe al menos una nota."
        }

        it("rechaza notas de una evaluación inexistente o ajena") {
            val vm = crearVm()
            vm.entrarComo(DOCENTE_MAT)
            vm.guardarCalificaciones("EV-X", mapOf("E3A-1" to "5,0")) { }
            vm.aviso.value?.texto shouldBe MENSAJE_EVALUACION_INEXISTENTE
            vm.logout()
            vm.entrarComo(DOCENTE_LEN)
            vm.guardarCalificaciones("EV1", mapOf("E3A-1" to "5,0")) { }
            vm.aviso.value?.texto shouldBe PoliticaAcceso.MENSAJE_SIN_CARGA
        }

        it("sin sesión no guarda notas") {
            val vm = crearVm()
            vm.guardarCalificaciones("EV1", mapOf("E3A-1" to "5,0")) { }
            vm.aviso.value?.texto shouldBe PoliticaAcceso.MENSAJE_SIN_SESION
        }

        it("elimina una evaluación propia, pero no una inexistente ni una ajena") {
            val fuente = FuenteEnMemoria()
            val vm = crearVm(fuente)
            vm.eliminarEvaluacion("EV1") { }
            vm.aviso.value?.texto shouldBe PoliticaAcceso.MENSAJE_SIN_SESION

            vm.entrarComo(DOCENTE_LEN)
            vm.eliminarEvaluacion("EV1") { }
            vm.aviso.value?.texto shouldBe PoliticaAcceso.MENSAJE_SIN_CARGA
            vm.logout()

            vm.entrarComo(DOCENTE_MAT)
            vm.eliminarEvaluacion("EV-X") { }
            vm.aviso.value?.texto shouldBe MENSAJE_EVALUACION_INEXISTENTE
            vm.eliminarEvaluacion("EV1") { }
            fuente.llamadas shouldContain "eliminarEvaluacion"
            vm.aviso.value?.texto shouldBe "Evaluación eliminada."
        }

        it("filtra evaluaciones y notas, valida una nota y calcula los desfases para UTP") {
            val vm = crearVm()
            vm.evaluacionesDe("C3A", "MAT").map { it.id } shouldBe listOf("EV1")
            vm.calificacionesDe("EV1").size shouldBe 2
            vm.validarNota("5,8").shouldBeNull()
            vm.validarNota("0,5").shouldNotBeNull()
            vm.desfases.value shouldBe calcularDesfases(
                MockData.cargas, MockData.evaluaciones, MockData.calificaciones, MockData.estudiantes,
                MockData.cursos, MockData.asignaturas, hoy()
            )
        }
    }

    describe("hoja de vida (RF-10, RF-11)") {
        it("el docente registra una anotación firmada") {
            val fuente = FuenteEnMemoria()
            val vm = crearVm(fuente)
            vm.entrarComo(DOCENTE_MAT)
            vm.registrarAnotacion("E3A-1", TipoAnotacion.POSITIVA, "Lidera el trabajo en grupo con respeto.") { }
            fuente.llamadas shouldContain "registrarAnotacion"
            vm.aviso.value?.texto shouldBe "Anotación registrada y firmada."
        }

        it("rechaza un estudiante inexistente y una descripción demasiado corta") {
            val fuente = FuenteEnMemoria()
            val vm = crearVm(fuente)
            vm.entrarComo(DOCENTE_MAT)
            vm.registrarAnotacion("E9Z-1", TipoAnotacion.POSITIVA, "Descripción suficientemente larga") { }
            vm.aviso.value?.texto shouldBe "El estudiante no existe."
            vm.registrarAnotacion("E3A-1", TipoAnotacion.NEGATIVA, "Corta") { }
            vm.aviso.value?.texto shouldBe "Revisa la descripción de la anotación."
            fuente.llamadas shouldNotContain "registrarAnotacion"
        }

        it("solo el docente con carga en el curso puede anotar") {
            val vm = crearVm()
            vm.registrarAnotacion("E3A-1", TipoAnotacion.POSITIVA, "Descripción suficientemente larga") { }
            vm.aviso.value?.texto shouldBe PoliticaAcceso.MENSAJE_SIN_SESION
            vm.entrarComo(UTP)
            vm.registrarAnotacion("E3A-1", TipoAnotacion.POSITIVA, "Descripción suficientemente larga") { }
            vm.aviso.value?.texto shouldBe PoliticaAcceso.MENSAJE_SIN_PERMISO
            vm.logout()
            vm.entrarComo(DOCENTE_LEN)
            vm.registrarAnotacion("E3A-1", TipoAnotacion.POSITIVA, "Descripción suficientemente larga") { }
            vm.aviso.value?.texto shouldBe PoliticaAcceso.MENSAJE_SIN_CARGA
        }

        it("filtra anotaciones por estudiante y tipo, y detecta las que requieren intervención") {
            val vm = crearVm()
            vm.anotacionesDe("E3A-1").map { it.id } shouldBe listOf("AN1")
            vm.anotacionesPorTipo(null).size shouldBe 2
            vm.anotacionesPorTipo(TipoAnotacion.NEGATIVA).map { it.id } shouldBe listOf("AN2")
            vm.validarNuevaAnotacion(null, null, "").hayErrores.shouldBeTrue()
            vm.alertasAnotaciones.value shouldBe calcularAnotacionesIntervencion(MockData.anotaciones)
        }
    }

    describe("panel de Dirección y auditoría (RF-12, RF-13)") {
        it("expone la auditoría y el resumen por curso") {
            val vm = crearVm()
            vm.auditoria.value shouldBe MockData.auditoria
            vm.resumenCursos.value shouldBe calcularResumenPorCurso(
                MockData.cursos, MockData.cargas, MockData.asistencias, MockData.sesiones,
                MockData.evaluaciones, MockData.calificaciones, MockData.anotaciones, MockData.estudiantes, hoy()
            )
        }
    }

    describe("modo local y modo servidor") {
        it("parte en el modo indicado y no hace nada si se elige el mismo modo") {
            val fuente = FuenteEnMemoria()
            val vm = crearVm(fuente)
            vm.modoLocal.value.shouldBeTrue()
            vm.cambiarModoLocal(true)
            fuente.llamadas shouldNotContain "retirarToken"
        }

        it("cambiar de modo cierra la sesión abierta") {
            val vm = crearVm()
            vm.entrarComo(DOCENTE_MAT)
            vm.cambiarModoLocal(false)
            vm.modoLocal.value.shouldBeFalse()
            vm.usuarioActivo.value.shouldBeNull()
            vm.servidorUi.value.resultado shouldBe "Modo servidor activado."
            vm.servidorVigente.value shouldBe ""   // la URL del servidor queda pendiente (API REST)
        }

        it("tras un fallo de conexión se puede volver al modo local") {
            val vm = crearVm(modoLocal = false)
            vm.usarModoLocal()
            vm.modoLocal.value.shouldBeTrue()
            vm.servidorUi.value.resultado shouldBe "Modo local activado: la app usa solo los datos de este equipo."
        }

        it("en modo servidor sincroniza al ingresar") {
            val fuente = FuenteEnMemoria()
            val vm = crearVm(fuente, modoLocal = false)
            vm.entrarComo(DOCENTE_MAT)
            fuente.llamadas shouldContain "sincronizar"
            vm.estadoSync.value shouldBe EstadoSincronizacion.AlDia
        }

        it("reintentar la sincronización informa fallos, falta de red y sesión vencida") {
            val fuente = FuenteEnMemoria()
            val vm = crearVm(fuente, modoLocal = false)
            vm.sincronizar()   // sin sesión: no hace nada
            fuente.llamadas shouldNotContain "sincronizar"

            vm.entrarComo(DOCENTE_MAT)
            fuente.resultadoSincronizar = ApiResult.Error("Error del servidor", 500)
            vm.sincronizar()
            vm.estadoSync.value shouldBe EstadoSincronizacion.Fallo("Error del servidor")

            fuente.resultadoSincronizar = ApiResult.SinConexion("Sin conexión.")
            vm.sincronizar()
            vm.estadoSync.value.shouldBeInstanceOf<EstadoSincronizacion.SinConexion>()

            fuente.errorSincronizar = IllegalStateException("caída")
            vm.sincronizar()
            vm.estadoSync.value shouldBe EstadoSincronizacion.Fallo("No se pudo sincronizar. Intenta nuevamente.")

            fuente.errorSincronizar = null
            fuente.resultadoSincronizar = ApiResult.Error("No autorizado", 401)
            vm.sincronizar()
            vm.usuarioActivo.value.shouldBeNull()
            vm.login.value.errores.general shouldBe MENSAJE_SESION_EXPIRADA
        }

        it("el cuadro Servidor guarda lo escrito y en modo local no muestra URL") {
            val vm = crearVm()
            vm.abrirServidor()
            vm.servidorUi.value.url shouldBe ""
            vm.onUrlServidorChange("http://192.168.1.10:3000/")
            vm.servidorUi.value.url shouldBe "http://192.168.1.10:3000/"
        }

        it("restablece los datos locales e informa si no pudo") {
            val fuente = FuenteEnMemoria()
            val vm = crearVm(fuente)
            vm.restablecerDatosLocales()
            vm.servidorUi.value.resultado shouldBe "Datos locales restablecidos a los de ejemplo."
            vm.servidorUi.value.resultadoEsError.shouldBeFalse()

            fuente.errorAlRestablecer = IllegalStateException("disco")
            vm.restablecerDatosLocales()
            vm.servidorUi.value.resultado shouldBe "No se pudieron restablecer los datos locales."
            vm.servidorUi.value.resultadoEsError.shouldBeTrue()
        }
    }
})

// ---------------------------------------------------------------------------------------------
// Ayudas de las pruebas
// ---------------------------------------------------------------------------------------------

private val DOCENTE_MAT = "docente.mat@libromp.cl" to "docente123"   // U1: Matemática en 3° y 4° Básico A
private val DOCENTE_LEN = "docente.len@libromp.cl" to "docente123"   // U2: Lenguaje en 4° Básico A
private val UTP = "utp@libromp.cl" to "utp123"
private val INSPECTORIA = "inspectoria@libromp.cl" to "inspectoria123"

private fun crearVm(fuente: FuenteEnMemoria = FuenteEnMemoria(), modoLocal: Boolean = true) =
    LibroMpazViewModel(
        application = mockk<Application>(relaxed = true),
        modo = PreferenciaModoPersistente(AlmacenModoFalso(), valorInicial = modoLocal),
        fuente = fuente
    )

/** Escribe correo y clave, toca "Ingresar" y devuelve el perfil al que navegaría la app (null si no entró). */
private fun LibroMpazViewModel.entrarComo(credenciales: Pair<String, String>): Perfil? {
    var perfil: Perfil? = null
    onUsuarioChange(credenciales.first)
    onClaveChange(credenciales.second)
    ingresar { perfil = it }
    return perfil
}

/** Todos los estudiantes del curso presentes (así parte la pantalla de asistencia, RF-04). */
private fun presentes(cursoId: String): Map<String, EstadoAsistencia> =
    MockData.estudiantes.filter { it.cursoId == cursoId }.associate { it.id to EstadoAsistencia.PRESENTE }
