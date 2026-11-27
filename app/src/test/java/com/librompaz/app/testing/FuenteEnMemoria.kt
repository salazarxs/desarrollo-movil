package com.librompaz.app.testing

import com.librompaz.app.data.MockData
import com.librompaz.app.data.remote.ApiResult
import com.librompaz.app.data.repository.LibroMpazDatos
import com.librompaz.app.data.repository.ResultadoLogin
import com.librompaz.app.data.repository.verificarCredenciales
import com.librompaz.app.model.Anotacion
import com.librompaz.app.model.Asignatura
import com.librompaz.app.model.Calificacion
import com.librompaz.app.model.CargaDocente
import com.librompaz.app.model.Curso
import com.librompaz.app.model.EstadoAsistencia
import com.librompaz.app.model.Estudiante
import com.librompaz.app.model.Evaluacion
import com.librompaz.app.model.ObjetivoAprendizaje
import com.librompaz.app.model.RegistroAsistencia
import com.librompaz.app.model.RegistroAuditoria
import com.librompaz.app.model.SesionClase
import com.librompaz.app.model.TipoAnotacion
import com.librompaz.app.model.Usuario
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

/**
 * [LibroMpazDatos] en memoria para probar el ViewModel sin Room ni red. Publica los datos ficticios de
 * [MockData] (el mismo colegio de la app: 2 cursos, 12 estudiantes, 3 cargas, etc.) y anota cada
 * escritura en [llamadas] junto con sus argumentos principales, para verificar QUÉ le pidió el ViewModel.
 *
 * Cada comportamiento se puede ajustar por prueba:
 *  - [resultadoEscritura]: lo que devuelven las escrituras (Exito, Error del servidor o SinConexion).
 *  - [errorEscritura]: excepción que lanzan las escrituras (simula que Room falla).
 *  - [pausaEscritura]: si no es null, las escrituras esperan a que se complete (simula un guardado lento).
 *  - [resultadoLogin] / [errorLogin]: fuerzan la respuesta de ingresar; si son null se validan las
 *    credenciales contra MockData con la misma regla del modo local (verificarCredenciales).
 *  - [resultadoSincronizar] / [errorSincronizar], [errorAlPoblar], [errorAlRestablecer].
 */
class FuenteEnMemoria : LibroMpazDatos {

    val llamadas = mutableListOf<String>()

    var resultadoEscritura: ApiResult<Unit> = ApiResult.Exito(Unit)
    var errorEscritura: Exception? = null
    var pausaEscritura: CompletableDeferred<Unit>? = null
    var resultadoLogin: ResultadoLogin? = null
    var errorLogin: Throwable? = null
    var resultadoSincronizar: ApiResult<Unit> = ApiResult.Exito(Unit)
    var errorSincronizar: Exception? = null
    var errorAlPoblar: Exception? = null
    var errorAlRestablecer: Exception? = null

    // Argumentos de la última escritura de cada tipo.
    var ultimaAsistencia: Map<String, EstadoAsistencia>? = null
    var ultimasNotas: Map<String, Double>? = null
    var ultimoSinNota: List<String>? = null
    var ultimoDetalle: String? = null

    val cursosFlujo = MutableStateFlow(MockData.cursos)
    val asignaturasFlujo = MutableStateFlow(MockData.asignaturas)
    val estudiantesFlujo = MutableStateFlow(MockData.estudiantes)
    val objetivosFlujo = MutableStateFlow(MockData.objetivos)
    val cargasFlujo = MutableStateFlow(MockData.cargas)
    val asistenciasFlujo = MutableStateFlow(MockData.asistencias)
    val sesionesFlujo = MutableStateFlow(MockData.sesiones)
    val evaluacionesFlujo = MutableStateFlow(MockData.evaluaciones)
    val calificacionesFlujo = MutableStateFlow(MockData.calificaciones)
    val anotacionesFlujo = MutableStateFlow(MockData.anotaciones)
    val auditoriaFlujo = MutableStateFlow(MockData.auditoria)

    override val cursos: Flow<List<Curso>> = cursosFlujo
    override val asignaturas: Flow<List<Asignatura>> = asignaturasFlujo
    override val estudiantes: Flow<List<Estudiante>> = estudiantesFlujo
    override val objetivos: Flow<List<ObjetivoAprendizaje>> = objetivosFlujo
    override val cargas: Flow<List<CargaDocente>> = cargasFlujo
    override val asistencias: Flow<List<RegistroAsistencia>> = asistenciasFlujo
    override val sesiones: Flow<List<SesionClase>> = sesionesFlujo
    override val evaluaciones: Flow<List<Evaluacion>> = evaluacionesFlujo
    override val calificaciones: Flow<List<Calificacion>> = calificacionesFlujo
    override val anotaciones: Flow<List<Anotacion>> = anotacionesFlujo
    override val auditoria: Flow<List<RegistroAuditoria>> = auditoriaFlujo

    override fun cargasDe(docenteId: String): Flow<List<CargaDocente>> =
        cargasFlujo.map { lista -> lista.filter { it.docenteId == docenteId } }

    override suspend fun poblarSiVacia() {
        llamadas += "poblarSiVacia"
        errorAlPoblar?.let { throw it }
    }

    override suspend fun ingresar(correo: String, clave: String): ResultadoLogin {
        llamadas += "ingresar"
        errorLogin?.let { throw it }
        return resultadoLogin ?: verificarCredenciales(MockData.usuarios.find { it.usuario == correo }, clave)
    }

    override fun retirarToken(): String? {
        llamadas += "retirarToken"
        return null
    }

    override suspend fun cerrarSesionRemota(token: String?) {
        llamadas += "cerrarSesionRemota"
    }

    override suspend fun sincronizar(usuario: Usuario): ApiResult<Unit> {
        llamadas += "sincronizar"
        errorSincronizar?.let { throw it }
        return resultadoSincronizar
    }

    override suspend fun asistenciaDe(cursoId: String, fecha: String): List<RegistroAsistencia> {
        llamadas += "asistenciaDe"
        return asistenciasFlujo.value.filter { it.cursoId == cursoId && it.fecha == fecha }
    }

    private suspend fun escribir(operacion: String, detalle: String): ApiResult<Unit> {
        llamadas += operacion
        ultimoDetalle = detalle
        pausaEscritura?.await()
        errorEscritura?.let { throw it }
        return resultadoEscritura
    }

    override suspend fun guardarAsistencia(
        usuario: Usuario,
        cursoId: String,
        fecha: String,
        estados: Map<String, EstadoAsistencia>,
        detalle: String
    ): ApiResult<Unit> {
        ultimaAsistencia = estados
        return escribir("guardarAsistencia", detalle)
    }

    override suspend fun guardarSesion(
        usuario: Usuario,
        cursoId: String,
        asignaturaId: String,
        fecha: String,
        bloque: String,
        oaIds: List<String>,
        contenido: String,
        detalle: String
    ): ApiResult<Unit> = escribir("guardarSesion", detalle)

    override suspend fun crearEvaluacion(
        usuario: Usuario,
        cursoId: String,
        asignaturaId: String,
        nombreInstrumento: String,
        fecha: String,
        detalle: String
    ): ApiResult<Unit> = escribir("crearEvaluacion", detalle)

    override suspend fun eliminarEvaluacion(usuario: Usuario, evaluacion: Evaluacion, detalle: String): ApiResult<Unit> =
        escribir("eliminarEvaluacion", detalle)

    override suspend fun guardarCalificaciones(
        usuario: Usuario,
        evaluacionId: String,
        notas: Map<String, Double>,
        sinNota: List<String>,
        detalle: String
    ): ApiResult<Unit> {
        ultimasNotas = notas
        ultimoSinNota = sinNota
        return escribir("guardarCalificaciones", detalle)
    }

    override suspend fun registrarAnotacion(
        usuario: Usuario,
        estudianteId: String,
        tipo: TipoAnotacion,
        descripcion: String,
        detalle: String
    ): ApiResult<Unit> = escribir("registrarAnotacion", detalle)

    override suspend fun restablecerDatosLocales() {
        llamadas += "restablecerDatosLocales"
        errorAlRestablecer?.let { throw it }
    }
}
