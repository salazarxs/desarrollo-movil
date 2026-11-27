package com.librompaz.app.data.repository

import androidx.room.withTransaction
import com.librompaz.app.data.MockData
import com.librompaz.app.data.local.AcademicoDao
import com.librompaz.app.data.local.AnotacionDao
import com.librompaz.app.data.local.AppDatabase
import com.librompaz.app.data.local.AsistenciaDao
import com.librompaz.app.data.local.AuditoriaDao
import com.librompaz.app.data.local.CalificacionDao
import com.librompaz.app.data.local.SesionDao
import com.librompaz.app.data.local.UsuarioDao
import com.librompaz.app.data.remote.ApiResult
import com.librompaz.app.domain.idCalificacion
import com.librompaz.app.model.Anotacion
import com.librompaz.app.model.Calificacion
import com.librompaz.app.model.EstadoAsistencia
import com.librompaz.app.model.Perfil
import com.librompaz.app.model.RegistroAsistencia
import com.librompaz.app.model.RegistroAuditoria
import com.librompaz.app.model.SesionClase
import com.librompaz.app.model.TipoAnotacion
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.coVerifyOrder
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.slot
import io.mockk.unmockkAll
import io.mockk.verify
import kotlinx.coroutines.flow.flowOf

/**
 * Pruebas unitarias del REPOSITORY LOCAL (modo local, Room) con Kotest (estilo FunSpec) y MockK.
 *
 * No se abre una base real: AppDatabase y sus DAO son mocks de MockK. La transacción de Room
 * (db.withTransaction, una función de extensión) se reemplaza con mockkStatic para que ejecute el bloque
 * tal cual. Así se verifica la lógica propia del repositorio:
 *  - RN-02: cada escritura queda auditada dentro de la misma transacción (CREAR / MODIFICAR / ELIMINAR).
 *  - RN-05: la asistencia reemplaza la del mismo curso y fecha.
 *  - Notas que se dejaron en blanco se eliminan.
 *  - Los datos de ejemplo se cargan solo si la base está vacía y en el orden de las claves foráneas.
 */
class LibroMpazRepositoryTest : FunSpec({

    beforeSpec { mockkStatic("androidx.room.RoomDatabaseKt") }
    afterSpec { unmockkAll() }

    context("lecturas") {
        test("expone los Flow de los DAO y filtra las cargas por docente en la consulta") {
            val e = Escenario()
            every { e.academico.cargasDe("U1") } returns flowOf(MockData.cargas.filter { it.docenteId == "U1" })
            e.repo.cargasDe("U1")
            verify { e.academico.cargasDe("U1") }
            verify { e.academico.cursos() }
            verify { e.auditoria.todos() }
        }

        test("asistenciaDe consulta el curso y la fecha") {
            val e = Escenario()
            coEvery { e.asistencia.delCursoEnFecha("C3A", "2026-10-01") } returns MockData.asistencias
            e.repo.asistenciaDe("C3A", "2026-10-01") shouldBe MockData.asistencias
        }
    }

    context("sesión (modo local)") {
        test("acepta las credenciales con el hash guardado en Room y busca el correo sin espacios") {
            val e = Escenario()
            val docente = MockData.usuarios.first()
            coEvery { e.usuarios.buscarPorUsuario("docente.mat@libromp.cl") } returns docente
            e.repo.ingresar("  docente.mat@libromp.cl ", "docente123") shouldBe ResultadoLogin.Aceptado(docente)
        }

        test("un correo inexistente da el mensaje genérico") {
            val e = Escenario()
            coEvery { e.usuarios.buscarPorUsuario(any()) } returns null
            e.repo.ingresar("nadie@libromp.cl", "x") shouldBe ResultadoLogin.Rechazado(MENSAJE_CREDENCIALES)
        }

        test("no hay token, ni cierre remoto, ni nada que sincronizar") {
            val e = Escenario()
            e.repo.retirarToken().shouldBeNull()
            e.repo.cerrarSesionRemota("token")
            e.repo.sincronizar(MockData.usuarios.first()).shouldBeInstanceOf<ApiResult.Exito<Unit>>()
        }
    }

    context("datos de ejemplo") {
        test("si la base ya tiene usuarios no inserta nada") {
            val e = Escenario()
            coEvery { e.usuarios.contar() } returns 5
            e.repo.poblarSiVacia()
            coVerify(exactly = 0) { e.usuarios.insertarTodos(any()) }
        }

        test("con la base vacía carga MockData en orden: primero las tablas padre") {
            val e = Escenario()
            coEvery { e.usuarios.contar() } returns 0
            e.repo.poblarSiVacia()
            coVerifyOrder {
                e.usuarios.insertarTodos(MockData.usuarios)
                e.academico.insertarCursos(MockData.cursos)
                e.academico.insertarAsignaturas(MockData.asignaturas)
                e.academico.insertarEstudiantes(MockData.estudiantes)
                e.academico.insertarObjetivos(MockData.objetivos)
                e.academico.insertarCargas(MockData.cargas)
                e.asistencia.guardar(MockData.asistencias)
                e.sesiones.insertarTodas(MockData.sesiones)
                e.calificaciones.insertarEvaluaciones(MockData.evaluaciones)
                e.calificaciones.guardarNotas(MockData.calificaciones)
                e.anotaciones.insertarTodas(MockData.anotaciones)
                e.auditoria.insertarTodos(MockData.auditoria)
            }
        }

        test("restablecer borra todas las tablas y vuelve a cargar los datos de ejemplo") {
            val e = Escenario()
            coEvery { e.usuarios.contar() } returns 0
            e.repo.restablecerDatosLocales()
            verify { e.db.clearAllTables() }
            coVerify { e.usuarios.insertarTodos(MockData.usuarios) }
        }
    }

    context("escrituras auditadas (RN-02)") {
        test("la primera asistencia del día se audita como CREAR, en una transacción") {
            val e = Escenario()
            coEvery { e.asistencia.delCursoEnFecha("C3A", "2026-10-02") } returns emptyList()
            val registros = slot<List<RegistroAsistencia>>()
            coEvery { e.asistencia.guardar(capture(registros)) } returns Unit

            val estados = mapOf("E3A-1" to EstadoAsistencia.PRESENTE, "E3A-2" to EstadoAsistencia.AUSENTE)
            e.repo.guardarAsistencia(DOCENTE, "C3A", "2026-10-02", estados, "Asistencia 3° Básico A, 2026-10-02")
                .shouldBeInstanceOf<ApiResult.Exito<Unit>>()

            registros.captured.map { it.estudianteId to it.estado } shouldContainExactlyInAnyOrder estados.toList()
            registros.captured.all { it.registradoPor == DOCENTE.nombre } shouldBe true
            e.auditado.captured.accion shouldBe "CREAR"
            e.auditado.captured.detalle shouldBe "Asistencia 3° Básico A, 2026-10-02"
            e.auditado.captured.perfil shouldBe Perfil.DOCENTE
            coVerify { e.db.withTransaction(any<suspend () -> Unit>()) }
        }

        test("corregir la asistencia de un día ya registrado se audita como MODIFICAR (RN-05)") {
            val e = Escenario()
            coEvery { e.asistencia.delCursoEnFecha("C3A", "2026-10-01") } returns MockData.asistencias
            e.repo.guardarAsistencia(DOCENTE, "C3A", "2026-10-01", mapOf("E3A-2" to EstadoAsistencia.PRESENTE), "corrección")
            e.auditado.captured.accion shouldBe "MODIFICAR"
        }

        test("registrar una clase inserta la sesión con su autor y la audita") {
            val e = Escenario()
            val sesion = slot<SesionClase>()
            coEvery { e.sesiones.insertar(capture(sesion)) } returns Unit
            e.repo.guardarSesion(DOCENTE, "C3A", "MAT", "2026-10-02", "Bloque 2", listOf("OA-MAT-2"), "Lectura", "detalle")
            sesion.captured.oaIds shouldBe listOf("OA-MAT-2")
            sesion.captured.registradoPor shouldBe DOCENTE.nombre
            e.auditado.captured.accion shouldBe "CREAR"
        }

        test("crear y eliminar una evaluación quedan auditados") {
            val e = Escenario()
            e.repo.crearEvaluacion(DOCENTE, "C3A", "MAT", "Control 2", "2026-10-10", "creada")
            coVerify { e.calificaciones.insertarEvaluacion(match { it.nombreInstrumento == "Control 2" && it.cursoId == "C3A" }) }
            e.auditado.captured.accion shouldBe "CREAR"

            val evaluacion = MockData.evaluaciones.first()
            e.repo.eliminarEvaluacion(DOCENTE, evaluacion, "eliminada")
            coVerify { e.calificaciones.eliminarEvaluacion(evaluacion) }
            e.auditado.captured.accion shouldBe "ELIMINAR"
        }

        test("las primeras notas se auditan como CREAR y usan un id por estudiante y evaluación") {
            val e = Escenario()
            coEvery { e.calificaciones.notasDe("EV9") } returns emptyList()
            val notas = slot<List<Calificacion>>()
            coEvery { e.calificaciones.guardarNotas(capture(notas)) } returns Unit

            e.repo.guardarCalificaciones(DOCENTE, "EV9", mapOf("E3A-1" to 6.5), emptyList(), "notas")

            notas.captured.single().id shouldBe idCalificacion("EV9", "E3A-1")
            notas.captured.single().nota shouldBe 6.5
            coVerify(exactly = 0) { e.calificaciones.eliminarNotas(any(), any()) }
            e.auditado.captured.accion shouldBe "CREAR"
        }

        test("cambiar notas existentes se audita como MODIFICAR y borra las que quedaron en blanco") {
            val e = Escenario()
            coEvery { e.calificaciones.notasDe("EV1") } returns MockData.calificaciones
            e.repo.guardarCalificaciones(DOCENTE, "EV1", mapOf("E3A-1" to 7.0), listOf("E3A-2"), "notas")
            coVerify { e.calificaciones.eliminarNotas("EV1", listOf("E3A-2")) }
            e.auditado.captured.accion shouldBe "MODIFICAR"
        }

        test("una anotación se guarda con la firma del docente y queda auditada") {
            val e = Escenario()
            val anotacion = slot<Anotacion>()
            coEvery { e.anotaciones.insertar(capture(anotacion)) } returns Unit
            e.repo.registrarAnotacion(DOCENTE, "E3A-1", TipoAnotacion.POSITIVA, "Ayuda a sus compañeros.", "detalle")
            anotacion.captured.firmadoPor shouldBe DOCENTE.nombre
            anotacion.captured.tipo shouldBe TipoAnotacion.POSITIVA
            e.auditado.captured.accion shouldBe "CREAR"
        }
    }
})

private val DOCENTE = MockData.usuarios.first()

/**
 * Base de datos y DAO falsos. withTransaction ejecuta el bloque recibido (como haría Room) y cada
 * registro de auditoría queda en [auditado] para revisarlo.
 */
private class Escenario {
    val usuarios = mockk<UsuarioDao>(relaxed = true)
    val academico = mockk<AcademicoDao>(relaxed = true)
    val asistencia = mockk<AsistenciaDao>(relaxed = true)
    val sesiones = mockk<SesionDao>(relaxed = true)
    val calificaciones = mockk<CalificacionDao>(relaxed = true)
    val anotaciones = mockk<AnotacionDao>(relaxed = true)
    val auditoria = mockk<AuditoriaDao>(relaxed = true)
    val auditado = slot<RegistroAuditoria>()

    val db = mockk<AppDatabase>(relaxed = true).also { db ->
        every { db.usuarioDao() } returns usuarios
        every { db.academicoDao() } returns academico
        every { db.asistenciaDao() } returns asistencia
        every { db.sesionDao() } returns sesiones
        every { db.calificacionDao() } returns calificaciones
        every { db.anotacionDao() } returns anotaciones
        every { db.auditoriaDao() } returns auditoria
        val bloque = slot<suspend () -> Unit>()
        coEvery { db.withTransaction(capture(bloque)) } coAnswers { bloque.captured.invoke() }
        coEvery { auditoria.insertar(capture(auditado)) } returns Unit
    }

    val repo = LibroMpazRepository(db)
}
