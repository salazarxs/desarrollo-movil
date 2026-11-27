# Rúbrica de evaluación — Evaluación Parcial 3

**DSY1105 · Desarrollo de Aplicaciones Móviles · Experiencia de Aprendizaje 3**

Esta evaluación se compone de dos instancias que suman el 30% de la asignatura: el Encargo (entrega en parejas, 6%) y la Presentación o defensa (individual, 24%).

| Instancia | Modalidad | Ponderación | Qué se evalúa |
|---|---|---|---|
| **Encargo** | Parejas, entrega en AVA y repositorio GitHub | 6% | Proyecto funcional: app Kotlin con Jetpack Compose, microservicios en Spring Boot, API externa, pruebas unitarias, APK firmado, GitHub |
| **Presentación / defensa** | Individual, presencial, 15 minutos por estudiante | 24% | Explicar, ejecutar y modificar en tiempo real tu propio proyecto, sin apoyo de IA ni de compañeros |

## Reglas que afectan la nota completa

- Si el proyecto no se ejecuta correctamente durante la defensa, los ítems posteriores al error se califican con 0, porque no hay base para pruebas, demostraciones ni modificaciones.
- Si se detectan cambios en el repositorio después de la fecha límite, se asigna 1.0 grupal e individual.
- La entrega grupal en AVA la sube un solo integrante, con el mismo contenido del repositorio. Si no se entrega en AVA, no hay otra vía y la nota es 1.0 grupal e individual.
- Cada estudiante debe activar el enlace de AVA individual con nombre, apellido, número de equipo y nombre de la aplicación. Si no lo activa dentro del plazo, no tiene derecho a la defensa y su nota individual es 1.0.
- La defensa es individual: tu nota depende solo de lo que demuestres. Si no puedes explicar el proyecto, ejecutarlo o modificarlo, se asume que no participaste activamente, aunque tu compañero/a haya construido bien el proyecto.
- Persistencia y servicio: la app puede funcionar con base de datos local (Room) o conectada al servicio REST entregado. Ambos modos se aceptan como equivalentes en la evaluación; lo que se exige es que el flujo completo (crear, leer, actualizar y eliminar) funcione de punta a punta en el modo que presentes, y que sepas explicar y modificar ese modo.
- No se admite el uso de IA ni de recursos de apoyo durante la defensa.

Las fechas y horarios exactos de entrega y defensa son los publicados en AVA.

## Parte A — Encargo en parejas (6% de la asignatura)

Niveles de logro: Muy buen desempeño 100% · Desempeño aceptable 60% · Desempeño incipiente 30% · Desempeño no logrado 0%. Un guion (–) indica que el indicador no tiene ese nivel.

| Indicador de evaluación (ponderación) | Muy buen desempeño 100% | Desempeño aceptable 60% | Desempeño incipiente 30% | No logrado 0% |
|---|---|---|---|---|
| **IE 3.1.1** App móvil con todas sus pantallas, formularios y flujos funcionales, sin errores de navegación o ejecución **(15%)** | Todas las pantallas, formularios y flujos completos y funcionales, sin errores de navegación ni de ejecución. | La mayoría de las pantallas y flujos funcionan. Hay errores menores o formularios incompletos. | Front end parcial: algunos flujos y formularios completos solo en parte de la interfaz. | Solo una parte limitada del front end, con errores evidentes de navegación, formularios sin lógica o sin interfaz. |
| **IE 3.1.2** Microservicios en Spring Boot con base de datos configurada y endpoints funcionales **(15%)** | Todos los microservicios requeridos, con base de datos operativa y endpoints funcionales y coherentes. | Microservicios requeridos, pero uno o más con errores de estructura o con endpoints que no funcionan. | – | Backend parcial: microservicios incompletos o bases de datos mal configuradas. |
| **IE 3.1.3** Integración de la app con los microservicios: enviar, recibir y actualizar datos **(15%)** | Integración funcional con flujos CRUD completos y sin errores. | Integrada, pero con errores parciales en uno o más flujos o con endpoints incompletos. | – | Comunicación limitada, con errores frecuentes o flujo incompleto. |
| **IE 3.1.4** Consumo de una API externa vía Retrofit, integrada al flujo visual sin interferir con los microservicios propios **(15%)** | Consume la API externa correctamente y se muestra en la app de forma coherente y funcional. | La API está implementada, pero sin integración clara en la interfaz o con errores parciales. | – | No se integra el consumo de una API externa o el servicio no opera. |
| **IE 3.2.1** Pruebas unitarias funcionales en los módulos de la app **(15%)** | Pruebas que cubren el 80% o más de la lógica (ViewModel o Repository), funcionales y con herramientas adecuadas (JUnit, MockK o Kotest). | – | – | Las pruebas no cubren el 80% del código o presentan errores en su ejecución. |
| **IE 3.3.1** APK firmado con su configuración técnica: build.gradle y .jks **(10%)** | APK firmado correctamente, con todos los archivos necesarios y configuración técnica funcional. | – | – | APK generado, pero con errores en la firma o sin los archivos y configuraciones correspondientes. |
| **IE 3.3.2** Control de versiones con GitHub **(15%)** | Colaboración efectiva evidenciada en commits técnicos de cada integrante. | Hay registros de uso de GitHub, pero con baja frecuencia o participación desigual. | – | Sin evidencia de uso real de control de versiones. |

### Qué debes entregar (encargo)

- Repositorio GitHub público, con acceso al docente, con el código de la app móvil y de los microservicios, donde se vean los commits de cada integrante.
- README.md con: nombre del proyecto, integrantes, funcionalidades, endpoints usados (API externa y microservicio), pasos para ejecutar y captura del APK firmado y del .jks.
- APK firmado y llave (.jks) generada.
- El mismo código fuente subido al enlace de AVA grupal.

## Parte B — Presentación / defensa individual (24% de la asignatura)

Duración: 15 minutos por estudiante, presencial, con el proyecto configurado y ejecutándose en emulador o dispositivo físico. El orden se define al azar.

Niveles de logro: Muy buen desempeño 100% · Desempeño aceptable 60% · Desempeño no logrado 0%.

| Indicador de evaluación (ponderación) | Muy buen desempeño 100% | Desempeño aceptable 60% | No logrado 0% |
|---|---|---|---|
| **IE 3.1.1** Demuestra el funcionamiento completo de la app, validando la interacción entre interfaz y microservicios **(12%)** | Demuestra con claridad y detalle todos los elementos de los microservicios y muestra dominio técnico. | Explica la mayoría de los componentes, con confusiones o imprecisiones menores. | Explicación superficial o incompleta, sin dominio evidente. |
| **IE 3.1.2** Explica estructura, lógica y funcionamiento de los microservicios: entidades, endpoints y persistencia **(12%)** | Explica con claridad y profundidad la estructura interna, identifica entidades, detalla endpoints, describe la persistencia y justifica sus decisiones técnicas. | Explica los principales componentes (entidades, endpoints y base de datos), con omisiones menores o justificación incompleta. | Comprensión parcial, con errores en la lógica de persistencia o explicaciones vagas. |
| **IE 3.1.3** Modificación o ajuste en tiempo real que afecta la app, los microservicios o la base de datos **(40%)** | Realiza correctamente una integración nueva o una modificación funcional que afecta la app, la base de datos y los microservicios, con dominio técnico. | Realiza la modificación, pero con errores menores o necesitando apoyo. | Intenta integrar o modificar, pero no logra ejecutar el cambio correctamente. |
| **IE 3.2.1** Ejecuta una prueba unitaria, explicando propósito, implementación y validación **(12%)** | Ejecuta una prueba funcional en tiempo real, explica cada paso y valida el resultado. | Demuestra la prueba, con errores menores o explicación parcial. | Prueba con errores graves o sin validación funcional. |
| **IE 3.2.2** Explica cómo las pruebas contribuyen a la seguridad, estabilidad y confiabilidad **(8%)** | Explica con claridad el rol de las pruebas y cómo apoyan la calidad del software. | – | Explicación parcial, sin relación técnica sólida. |
| **IE 3.3.1** Explica paso a paso la generación del APK firmado y su configuración **(8%)** | Explica detalladamente cada paso técnico para generar y firmar el APK. | – | Explica pasos generales, sin claridad técnica completa. |
| **IE 3.3.2** Expone su participación técnica en el desarrollo grupal, con evidencia en GitHub **(8%)** | Expone con claridad sus contribuciones técnicas en GitHub. | – | Justificación poco clara o con baja participación técnica. |

### Recorrido de la defensa (15 minutos)

1. **Inicio del proyecto y entorno:** ejecución en emulador o dispositivo, configuración y dependencias de la app y de los microservicios, y microservicios en ejecución.
2. **Arquitectura general:** justificar la estructura MVVM y la de los microservicios, y explicar los paquetes de ambos.
3. **Microservicios creados:** explicar cada uno, justificar los endpoints y mostrar el consumo en tiempo real desde la app.
4. **Consumo de API externa:** mostrar el funcionamiento y la estructura del RetrofitService, y explicar las diferencias entre consumir una API y un microservicio.
5. **Persistencia remota:** mostrar el flujo de datos con llamada a microservicio, verificar su lógica e insertar, actualizar o eliminar datos según indique el docente.
6. **Pruebas unitarias:** ejecutarlas en tiempo real, justificar qué lógica se prueba, qué se mockea y cómo.
7. **Firma y generación del APK:** mostrar el APK y la firma, y explicar paso a paso cómo se generó.
8. **Colaboración:** mostrar GitHub (commits y ramas) y explicar tu aporte técnico al equipo.
9. **Modificación en tiempo real:** corregir un error o integrar una funcionalidad nueva (endpoint, API o prueba).

Puedes pedir que se repita una pregunta si no la entiendes y puedes anotar los pasos que vas a seguir. Se evalúa tanto lo que haces como lo que explicas.

## Lista de verificación antes de entregar

- [ ] La app y los microservicios ejecutan desde cero con los pasos del README.
- [ ] Todas las pantallas y formularios funcionan, sin errores de navegación.
- [ ] Los microservicios Spring Boot tienen base de datos activa y endpoints funcionales.
- [ ] La app hace crear, leer, actualizar y eliminar, ya sea con la base local o contra el servicio REST.
- [ ] Una API externa se consume con Retrofit y se muestra en la interfaz.
- [ ] Las pruebas unitarias cubren al menos el 80% de la lógica y pasan.
- [ ] APK firmado, .jks y configuración incluidos, con captura en el README.
- [ ] Repositorio público con commits de cada integrante.
- [ ] Entregado en AVA grupal y enlace individual activado por cada integrante.
- [ ] Ningún cambio en el repositorio después de la fecha límite.
