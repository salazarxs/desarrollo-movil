# Cambios del avance 3 — LibroMpaz

Guía para el equipo: qué se cambió en el código, dónde está y cómo explicarlo en la presentación.

## Contexto: qué pidió el docente

Por correo, el docente acotó el avance 3:

1. Terminar lo pendiente de la rúbrica anterior.
2. **Agregar pruebas unitarias usando JUnit 5 y Kotest.**
3. **Firmar el APK para publicación.**
4. La **API REST queda pendiente** por falta de ambiente backend.

Por eso la app se presenta en **modo local (Room)**. La rúbrica lo acepta como equivalente al servicio REST, siempre que el CRUD (crear, leer, actualizar y eliminar) funcione de punta a punta y sepamos explicarlo y modificarlo.

## Resumen en números

| Qué | Antes | Ahora |
|---|---|---|
| Framework de pruebas unitarias | JUnit 4 | **JUnit 5 (Jupiter) + Kotest** |
| Pruebas unitarias | 151 (100 activas) | **225 (174 activas, todas pasan)** |
| Pruebas del ViewModel | 0 | **59** (Kotest) |
| Pruebas del repositorio local (Room) | 0 directas | **15** (Kotest + MockK) |
| Medición de cobertura | No había | **JaCoCo: 95,7 % de líneas** (ViewModel 92 %, repositorio local 100 %) |
| La build compilaba | **No** (error en `build.gradle.kts`) | Sí |

Las 51 pruebas desactivadas son las del modo servidor (API REST), pendientes por indicación docente.

---

## 1. Se arregló un error que impedía compilar

**Archivo:** `app/build.gradle.kts` (primeras líneas)

**Qué pasaba:** el proyecto no compilaba. La configuración de la firma usaba `java.util.Properties()`, y en el lenguaje de Gradle (Kotlin DSL) la palabra `java` apunta a la configuración `java` del proyecto y no al paquete de Java.

**Cambio:**

```kotlin
// Antes (no compila)
val propiedadesDeFirma = java.util.Properties().apply { ... }

// Ahora
import java.util.Properties
...
val propiedadesDeFirma = Properties().apply { ... }
```

**Cómo explicarlo:** "El script de Gradle que lee las claves de firma tenía un conflicto de nombres. Lo resolvimos importando la clase `Properties` explícitamente."

---

## 2. Dependencias de JUnit 5 y Kotest

**Archivos:** `gradle/libs.versions.toml` y `app/build.gradle.kts`

**Qué se agregó:**

```kotlin
// app/build.gradle.kts
testImplementation(platform(libs.junit.bom))        // JUnit 5.10.3 (versiones alineadas)
testImplementation(libs.junit.jupiter)              // JUnit 5: @Test, Assertions
testRuntimeOnly(libs.junit.platform.launcher)
testImplementation(libs.kotest.runner.junit5)       // Kotest 5.9.1: corre sobre la plataforma JUnit 5
testImplementation(libs.kotest.assertions.core)     // shouldBe, shouldContain, ...

android {
    testOptions {
        unitTests.all { it.useJUnitPlatform() }     // le dice a Gradle que use JUnit 5
    }
}
```

- Se **quitó JUnit 4** de las pruebas unitarias.
- Las pruebas de interfaz (`src/androidTest`) **siguen en JUnit 4**, porque Android solo corre las pruebas instrumentadas con JUnit 4.
- Se mantienen **MockK** (para simular objetos) y **kotlinx-coroutines-test** (para controlar las corrutinas).

**Cómo explicarlo:**

- **JUnit 5** es la plataforma que ejecuta las pruebas.
- **Kotest** es un framework de pruebas para Kotlin que corre encima de JUnit 5. Permite escribir las pruebas como especificaciones legibles (`describe` / `it`) y usar aserciones como `resultado shouldBe esperado`.
- `useJUnitPlatform()` es lo que permite que Gradle encuentre las pruebas de Kotest.

---

## 3. Migración de las pruebas existentes a JUnit 5

**Archivos:** las 16 clases de `app/src/test/java/com/librompaz/app/**`

**Cambio mecánico:**

| JUnit 4 | JUnit 5 |
|---|---|
| `import org.junit.Test` | `import org.junit.jupiter.api.Test` |
| `import org.junit.Assert.assertEquals` | `import org.junit.jupiter.api.Assertions.assertEquals` |
| `@Ignore("...")` | `@Disabled("...")` |
| `assertTrue("mensaje", condicion)` | `assertTrue(condicion, "mensaje")` |

**Ojo con el último punto:** en JUnit 5 el mensaje de error va **al final**, no al principio. Se corrigió en `ClaveSeguraTest`, `MetricasTest`, `LoginLocalTest`, `ModoLocalSinRedTest`, `ReglasDeEscrituraTest` y `ValidacionesTest`.

Las pruebas del modo servidor (`data/remote/*Test.kt` y `LibroMpazApiRepositoryTest.kt`) quedaron con:

```kotlin
@Disabled("API REST pendiente: sin ambiente backend (indicación docente, avance 3)")
```

---

## 4. El ViewModel ahora recibe sus dependencias (para poder probarlo)

**Archivo:** `app/src/main/java/com/librompaz/app/viewmodel/LibroMpazViewModel.kt` (solo cambió el inicio de la clase)

**Problema:** el ViewModel creaba su propio repositorio con `AppDatabase.getInstance(application)`. Así no se podía probar sin una base de datos real de Android.

**Solución (inyección de dependencias por constructor):**

```kotlin
class LibroMpazViewModel internal constructor(
    application: Application,
    private val modo: PreferenciaModo,     // modo local / servidor
    fuente: LibroMpazDatos?                // null en la app; una fuente falsa en las pruebas
) : AndroidViewModel(application) {

    // Constructor que usa la app: arma todo igual que antes.
    constructor(application: Application) : this(
        application = application,
        modo = PreferenciaModoPersistente(AlmacenModoPreferencias(application), modoLocalInicial(BuildConfig.USAR_API)),
        fuente = null
    )

    private val repository: LibroMpazDatos = fuente ?: SelectorFuente(
        preferencia = modo,
        local = LibroMpazRepository(AppDatabase.getInstance(application, AppDatabase.NOMBRE_LOCAL)),
        servidor = LibroMpazApiRepository(...)
    )
```

- **La app funciona igual.** `viewModel()` en `AppNavigation` sigue usando el constructor `(Application)`. Hay una prueba que verifica que ese constructor existe.
- **Las pruebas** usan el constructor `internal` y le pasan una fuente de datos falsa (`FuenteEnMemoria`).
- El resto del ViewModel (las 800 líneas de lógica) **no cambió**.

**Cómo explicarlo:** "Para probar el ViewModel sin Room aplicamos inyección de dependencias. El ViewModel depende de la interfaz `LibroMpazDatos`, no de una base concreta. En la app recibe el repositorio real y en las pruebas, uno en memoria. Es el principio de inversión de dependencias, y MVVM lo facilita porque el ViewModel no conoce la base de datos."

---

## 5. Pruebas nuevas con Kotest

### 5.1 `LibroMpazViewModelTest.kt` — 59 pruebas del ViewModel

**Archivo:** `app/src/test/java/com/librompaz/app/viewmodel/LibroMpazViewModelTest.kt`
**Estilo:** Kotest `DescribeSpec` (`describe("módulo") { it("caso") { ... } }`)

| Bloque `describe` | Qué verifica |
|---|---|
| arranque | Puebla la base al iniciar; si falla, avisa sin cerrar la app; existe el constructor que usa la app |
| login (RF-01) | Campos vacíos, credenciales correctas e incorrectas (mensaje genérico, RN-01), errores del repositorio, sin conexión, cerrar sesión |
| alcance por rol (RF-02) | El docente ve solo sus cargas; los demás perfiles no tienen cargas |
| asistencia (RF-03/04/05) | Guardar OK; docente sin carga, UTP sin permiso, Inspectoría en cualquier curso; fecha futura, curso inexistente, lista ajena; porcentajes y alertas que se recalculan solos |
| guardado y mensajes | Error del servidor, sesión vencida (401), sin conexión, excepción de Room, **doble toque del botón Guardar** |
| registro de clase (RF-06/07) | Clase válida, errores por campo, sesión duplicada, OA de otra asignatura, UTP de solo lectura, OA trabajados |
| calificaciones (RF-08/09) | Crear evaluación, nombre duplicado, notas válidas, **notas en blanco se eliminan**, nota fuera de rango (RN-04), estudiante ajeno (RN-08), eliminar evaluación, desfases |
| hoja de vida (RF-10/11) | Anotación firmada, descripción corta, solo el docente con carga, alertas de intervención |
| panel de Dirección (RF-12/13) | Auditoría y resumen por curso |
| modo local / servidor | Cambiar de modo cierra la sesión, volver a modo local, sincronización, restablecer datos |

**Ejemplo para mostrar en la defensa:**

```kotlin
it("un docente sin carga en el curso no puede pasar asistencia (RN-03)") {
    val fuente = FuenteEnMemoria()
    val vm = crearVm(fuente)
    vm.entrarComo(DOCENTE_LEN)   // solo tiene 4° Básico A
    vm.guardarAsistencia("C3A", "2026-10-02", presentes("C3A")) { }
    vm.aviso.value?.texto shouldBe PoliticaAcceso.MENSAJE_SIN_CARGA
    fuente.llamadas shouldNotContain "guardarAsistencia"   // no llegó al repositorio
}
```

**Qué se mockea y cómo (lo preguntan en la defensa):**

| Qué se simula | Con qué | Por qué |
|---|---|---|
| La fuente de datos (repositorio) | `FuenteEnMemoria` (un *fake* escrito a mano, en `testing/`) | Usa los mismos datos ficticios de `MockData`, anota qué operaciones se pidieron y permite forzar resultados (error 409, 401, sin conexión, excepción, guardado lento) |
| `Application` de Android | `mockk<Application>(relaxed = true)` de **MockK** | El ViewModel la pide, pero en modo local no la usa |
| El hilo principal (`Dispatchers.Main`) | `Dispatchers.setMain(UnconfinedTestDispatcher())` | `viewModelScope` corre en el hilo principal de Android, que no existe en la JVM. Así las corrutinas terminan antes de revisar el resultado |

### 5.2 `LibroMpazRepositoryTest.kt` — 15 pruebas del repositorio local

**Archivo:** `app/src/test/java/com/librompaz/app/data/repository/LibroMpazRepositoryTest.kt`
**Estilo:** Kotest `FunSpec` (`context("...") { test("...") { ... } }`) + **MockK**

**Qué se mockea:**

- `AppDatabase` y sus 7 DAO se reemplazan con `mockk(relaxed = true)`. No se abre una base real.
- La transacción de Room (`db.withTransaction { }`) es una **función de extensión**, así que se simula con `mockkStatic("androidx.room.RoomDatabaseKt")` para que ejecute el bloque tal cual.
- Con `slot<RegistroAuditoria>()` se **captura** el registro de auditoría para revisar su contenido.

**Qué verifica:**

- **RN-02, auditoría automática:** cada escritura audita dentro de la misma transacción.
  - Primera asistencia del día → `CREAR`; corregir un día existente → `MODIFICAR` (RN-05).
  - Eliminar una evaluación → `ELIMINAR`.
- Las notas que se dejaron en blanco se eliminan; el id de la nota es evaluación + estudiante.
- La carga inicial inserta `MockData` **en orden** (tablas padre primero, por las claves foráneas) y solo si la base está vacía (`coVerifyOrder`).
- El login busca el correo sin espacios y compara el hash.

**Ejemplo:**

```kotlin
test("corregir la asistencia de un día ya registrado se audita como MODIFICAR (RN-05)") {
    val e = Escenario()
    coEvery { e.asistencia.delCursoEnFecha("C3A", "2026-10-01") } returns MockData.asistencias
    e.repo.guardarAsistencia(DOCENTE, "C3A", "2026-10-01", mapOf("E3A-2" to EstadoAsistencia.PRESENTE), "corrección")
    e.auditado.captured.accion shouldBe "MODIFICAR"
}
```

### 5.3 Doble de prueba nuevo

**Archivo:** `app/src/test/java/com/librompaz/app/testing/FuenteEnMemoria.kt`

Implementa la misma interfaz que el repositorio real (`LibroMpazDatos`), pero en memoria:

- Publica los datos de `MockData` como `StateFlow`.
- Guarda en `llamadas` qué operaciones se pidieron y con qué datos.
- Se puede configurar por prueba: `resultadoEscritura`, `errorEscritura`, `pausaEscritura`, `resultadoLogin`, etc.

---

## 6. Cobertura con JaCoCo (rúbrica: al menos 80 %)

**Archivo:** `app/build.gradle.kts` (plugin `jacoco`, `enableUnitTestCoverage = true` en `debug` y dos tareas al final del archivo)

```
./gradlew jacocoUnitTestReport          # genera el reporte HTML
./gradlew jacocoCoverageVerification    # falla si la cobertura de líneas baja del 80 %
```

Reporte: `app/build/reports/jacoco/jacocoUnitTestReport/html/index.html` (abrirlo en el navegador durante la defensa).

| Paquete | Cobertura de líneas |
|---|---|
| `viewmodel` (LibroMpazViewModel) | 92,2 % |
| `data/repository` (LibroMpazRepository, SelectorFuente, PreferenciaModo) | 99,3 % (LibroMpazRepository: 100 %) |
| `domain` (reglas de negocio) | 99,6 % |
| **Total medido** | **95,7 %** |

- **Qué se mide:** la lógica (ViewModel, repositorio y dominio).
- **Qué no se mide:**
  - `LibroMpazApiRepository`, del modo servidor, porque la API REST quedó pendiente por indicación docente.
  - Las pantallas Compose, que se prueban con pruebas instrumentadas (`src/androidTest`).
- **Lo que falta del 100 % en el ViewModel** son las funciones del cuadro "Servidor" que siguen como `TODO(E3-17)`.

---

## 7. Firma del APK

**Archivos:** `.gitignore`, `keystore.properties.example`, `app/build.gradle.kts` (sección `signingConfigs`, ya existía) y `README.md`

**Qué cambió:**

- `.gitignore` ahora excluye `keystore.properties`. Ese archivo contiene las claves y **no debe subirse a GitHub**.
- `keystore.properties.example` explica que el `.jks` va en `llave/` dentro del repositorio (la rúbrica pide entregarlo) y que las claves quedan fuera.

**Cómo funciona (para explicarlo paso a paso, IE 3.3.1):**

1. `keytool` crea la llave (`llave/librompaz.jks`): un par de claves RSA de 2048 bits, válido por 10.000 días.
2. `keystore.properties` guarda la ruta del `.jks`, el alias y las claves.
3. `app/build.gradle.kts` lee ese archivo y, si están los 4 datos, crea `signingConfigs.release` y lo asigna al build `release`.
4. `./gradlew assembleRelease` compila y **firma** el APK.
5. `apksigner verify` confirma que la firma V1/V2 es válida.

**Por qué se firma:** Android solo instala APKs firmados. La firma identifica al autor, y las actualizaciones de la app deben firmarse con la misma llave.

---

## 8. README actualizado

- Nueva sección **"Estado del avance 3"**.
- La defensa se presenta en **modo local**; la API REST está pendiente.
- La sección de TODO de la Experiencia 3 se marca como **pospuesta**.
- **"Cómo correr las pruebas"** se reescribió: comandos, tabla de archivos y frameworks, y cobertura.
- **"Cómo generar el APK firmado"** se reescribió, con espacio para las dos capturas.

---

## Lo que falta hacer (equipo)

- [ ] Crear la llave: `mkdir -p llave && keytool -genkeypair -v -keystore llave/librompaz.jks -alias librompaz -keyalg RSA -keysize 2048 -validity 10000`
- [ ] Copiar `keystore.properties.example` a `keystore.properties` y completar la ruta y las claves.
- [ ] `./gradlew assembleRelease`, y luego `apksigner verify --verbose --print-certs app/build/outputs/apk/release/app-release.apk`
- [ ] Guardar las capturas en `docs/capturas/apk-firmado.png` y `docs/capturas/jks.png` (las enlaza el README).
- [ ] Probar la app en un emulador: login `docente.mat@libromp.cl` / `docente123`, guardar asistencia, crear una evaluación y poner notas.
- [ ] Subir todo a GitHub (repositorio público, commits de cada integrante) y al AVA grupal antes de la fecha límite.

## ⚠️ Advertencia para la defensa

**No desactiven "Modo local (sin servidor)" en el cuadro "Servidor" del login.**

- En modo servidor aparecen los botones **Probar conexión**, **Guardar** y **Restablecer**. Llaman a funciones que siguen como `TODO(E3-16/E3-17)` y **cierran la app**.
- La rúbrica dice que si el proyecto falla durante la defensa, los ítems posteriores al error valen 0.

## Preguntas probables y respuesta corta

- **¿Por qué JUnit 5 y Kotest?** Lo pidió el docente. JUnit 5 es la plataforma que ejecuta las pruebas; Kotest corre encima y permite pruebas más legibles en Kotlin (`describe`/`it`, `shouldBe`).
- **¿Qué lógica prueban?** La del ViewModel (validaciones, permisos por perfil, mensajes, qué le pide al repositorio) y la del repositorio local (auditoría en la misma transacción, carga inicial, notas en blanco).
- **¿Qué se mockea?** El repositorio con un fake en memoria; `Application` y los DAO de Room con MockK; la transacción de Room con `mockkStatic`; el hilo principal con `Dispatchers.setMain`.
- **¿Cómo saben que cubren el 80 %?** Con JaCoCo: 95,7 % de líneas, y la tarea `jacocoCoverageVerification` falla si baja del 80 %.
- **¿Cómo ayudan las pruebas a la seguridad y estabilidad? (IE 3.2.2)**
  - Verifican el control de acceso: un docente no puede escribir en cursos ajenos y UTP o Dirección son de solo lectura.
  - Verifican que todo cambio queda auditado.
  - Verifican que la app no se cae si la base falla.
  - Detectan regresiones: si alguien rompe una regla, la prueba falla antes de publicar.
- **¿Qué cambiaron en el código de la app?** Solo el constructor del ViewModel, para poder inyectarle una fuente de datos falsa en las pruebas. La lógica no cambió.
- **¿Por qué no está la API REST?** El docente la dejó pendiente por falta de ambiente backend. La app usa Room en modo local, que la rúbrica acepta como equivalente.
- **Ejercicio para la modificación en vivo:** agregar una prueba nueva. Por ejemplo, que Dirección no pueda registrar anotaciones: copiar el caso "solo el docente con carga en el curso puede anotar" y usar `direccion@libromp.cl` / `direccion123`.
