# Plataforma Fintech Multicuenta

Plataforma que permite a cada usuario monitorear varias cuentas bancarias desde una sola interfaz, web y móvil, con recomendaciones automáticas de ahorro y alertas de movimientos inusuales. Integra APIs bancarias con formatos distintos y trata los datos personales conforme a la LOPDP.

**Diseño y Arquitectura de Software · UDLA** · David Morales

## Problema y alcance

Quien tiene cuentas en varios bancos debe entrar a una aplicación por cada una: no ve cuánto tiene en total, no nota los cobros repetidos y tarda en descubrir un movimiento que no hizo. Esta plataforma reúne esas cuentas en un solo lugar. Solo consulta: no hace transferencias ni pagos. Los tres bancos son simulados, con datos ficticios.

El problema completo, los estilos de arquitectura con sus ventajas y riesgos, los patrones y el cumplimiento de la LOPDP se explican en [`docs/arquitectura.md`](docs/arquitectura.md).

## Arquitectura

- Modelo C4 en IcePanel: [Nivel 1 · Contexto](https://s.icepanel.io/NB1pZ0su9uGM7r/A8Um), [Nivel 2 · Contenedores](https://s.icepanel.io/NB1pZ0su9uGM7r/HnJk), [Nivel 3 · Servicio de cuentas](https://s.icepanel.io/NB1pZ0su9uGM7r/DWme), [Nivel 3 · Servicio de consentimiento](https://s.icepanel.io/NB1pZ0su9uGM7r/G8Nz), [Nivel 3 · Servicio de alertas](https://s.icepanel.io/NB1pZ0su9uGM7r/3Tvl), [Nivel 3 · Servicio de recomendaciones](https://s.icepanel.io/NB1pZ0su9uGM7r/O9Kg)
- Contrato de la API en SwaggerHub: [fintech-multicuenta 1.0.0](https://app.swaggerhub.com/apis-docs/udla-3d2/fintech-multicuenta/1.0.0) (copia en [`docs/api`](docs/api/fintech-multicuenta-openapi.yaml))

## Estructura del repositorio

| Carpeta | Contenido |
|---|---|
| [`infra/postgres`](infra/postgres) | Script que crea una base y un usuario por microservicio |
| [`infra/vault`](infra/vault) | Gestor de claves: configuración de Vault, política de mínimo privilegio y rotación de la clave |
| [`infra/rabbitmq`](infra/rabbitmq) | Exchanges, colas *quorum* y colas de mensajes fallidos (DLQ) |
| [`infra/keycloak`](infra/keycloak) | Servicio de identidad: realm con roles, scopes, aplicaciones y usuarios de prueba |
| [`infra/keycloak-tema`](infra/keycloak-tema) | Aspecto de las pantallas de inicio de sesión |
| [`infra/monitoreo`](infra/monitoreo) | Prometheus con sus alertas y las pruebas de las alertas, Alertmanager y los tableros de Grafana |
| [`infra/balanceador`](infra/balanceador) | HAProxy: reparte las peticiones entre las réplicas y deja de usar la que falla |
| [`services/api-gateway`](services/api-gateway) | API Gateway: única entrada, validación del token, límite de peticiones y enrutamiento |
| [`services/ms-cuentas`](services/ms-cuentas) | Servicio de cuentas: adaptadores de los tres bancos con Circuit Breaker, caché, eventos y API REST |
| [`services/ms-consentimiento`](services/ms-consentimiento) | Servicio de consentimiento: autorizaciones por banco, derechos del titular y auditoría (LOPDP) |
| [`services/ms-alertas`](services/ms-alertas) | Servicio de alertas: reglas del usuario, bandeja de alertas y dispositivos |
| [`services/ms-recomendaciones`](services/ms-recomendaciones) | Servicio de recomendaciones: gastos por categoría y recomendaciones de ahorro |
| [`funciones/fn-detector`](funciones/fn-detector) | Función tipo Lambda que detecta movimientos inusuales; también corre en AWS Lambda |
| [`funciones/fn-notificador`](funciones/fn-notificador) | Función tipo Lambda que envía las alertas por push y correo |
| [`mensajeria-simulada`](mensajeria-simulada) | Servicio de push simulado (API de Expo con WireMock); el correo llega a Mailpit |
| [`bancos-simulados`](bancos-simulados) | Los tres bancos externos simulados con WireMock |
| [`herramientas`](herramientas) | Scripts para verificar la infraestructura, simular la caída de un banco, ejecutar las pruebas de un servicio, probar la seguridad de la entrada, probar la aplicación web, abrir la aplicación móvil en un teléfono, probar el flujo completo, probar las caídas, probar el monitoreo, probar las réplicas, medir la plataforma con carga, medir los índices, invocar la función detectora en AWS Lambda y desplegar las imágenes publicadas |
| [`aplicaciones/web`](aplicaciones/web) | Aplicación web en React: libreta, movimientos, alertas, permisos, derechos del titular y vista de soporte |
| [`aplicaciones/movil`](aplicaciones/movil) | Aplicación móvil en React Native con Expo: libreta, movimientos, alertas con avisos en el teléfono, permisos y derechos del titular |
| [`.github/workflows`](.github/workflows/ci.yml) | Integración y despliegue continuo: pruebas de cada pieza, imágenes Docker y despliegue de prueba en cada cambio |
| [`docs/arquitectura.md`](docs/arquitectura.md) | Problema, alcance, estilos, decisiones, patrones y LOPDP |
| [`docs/diagramas`](docs/diagramas) | Blueprint, estilos y patrones, infraestructura, despliegue y C4, en draw.io y en imagen |
| [`docs/atributos-de-calidad.md`](docs/atributos-de-calidad.md) | Caché, balanceo, indexación, redundancia, disponibilidad, concurrencia, latencia, costo y proyección, rendimiento y escalabilidad |
| [`docs/pruebas-de-carga.md`](docs/pruebas-de-carga.md) | Cómo se midió la plataforma, resultados y conclusiones |
| [`docs/api`](docs/api) | Contrato OpenAPI del API Gateway |

## Capas de datos, claves y mensajería

| Servicio | Imagen | Puerto | Uso |
|---|---|---|---|
| PostgreSQL | `postgres:17-alpine` | 5432 | Bases `fm_cuentas`, `fm_consentimiento`, `fm_alertas`, `fm_recomendaciones` y `fm_identidad` (Keycloak), cada una con su propio usuario |
| Redis | `redis:7.4-alpine` | 6379 | Caché del último saldo de cada cuenta y de los gastos por categoría, y conteo del límite de peticiones (política `volatile-lru`) |
| Vault | `hashicorp/vault:1.20` | sin publicar | Cifra los números de cuenta con el motor Transit; solo lo alcanza el servicio de cuentas, por la red `secretos` |
| RabbitMQ | `rabbitmq:4.1-management-alpine` | 5672 y 15672 | Eventos entre servicios con publicación y suscripción |

**Eventos en RabbitMQ**

| Exchange | Clave de enrutamiento | Cola suscriptora |
|---|---|---|
| `fm.movimientos` | `movimiento.nuevo` | `recomendaciones.movimiento-nuevo`, `detector.movimiento-nuevo` |
| `fm.alertas` | `movimiento.inusual` | `alertas.movimiento-inusual` |
| `fm.alertas` | `alerta.creada` | `notificador.alerta-creada` |
| `fm.consentimientos` | `consentimiento.otorgado` | `cuentas.consentimiento-otorgado`, `alertas.consentimiento-otorgado`, `recomendaciones.consentimiento-otorgado` |
| `fm.consentimientos` | `consentimiento.revocado`, `consentimiento.vencido` | `cuentas.consentimiento-revocado`, `alertas.consentimiento-revocado`, `recomendaciones.consentimiento-revocado` |
| `fm.consentimientos` | `datos.eliminados` | `consentimiento.datos-eliminados`, `alertas.datos-eliminados`, `recomendaciones.datos-eliminados` |

Cada cola de trabajo es de tipo *quorum* con un límite de 5 entregas. Si un mensaje falla 5 veces pasa a su cola `.dlq` a través del exchange `fm.dlx`, así un mensaje defectuoso no bloquea a los demás.

## Bancos simulados

Cada banco expone sus datos con un formato y una autenticación diferentes, como ocurriría con APIs bancarias reales. Son simulaciones con datos ficticios.

| Banco | Puerto | Formato | Autenticación | Rutas |
|---|---|---|---|---|
| Banco A | 8091 | JSON (REST) | OAuth2, credenciales de cliente | `POST /oauth/token`, `GET /api/v2/accounts/{cuenta}/balance`, `GET /api/v2/accounts/{cuenta}/transactions` |
| Banco B | 8092 | XML, decimales con coma y fechas `dd/MM/yyyy` | Encabezado `X-Api-Key` | `GET /bancob/servicios/saldo?cuenta=`, `GET /bancob/servicios/movimientos?cuenta=` |
| Banco C | 8093 | Extracto CSV separado por `;` | Básica | `GET /extractos/{cuenta}.csv` |

Cuentas de prueba: `2200456789` (Banco A), `0457812390` (Banco B) y `7788001122` (Banco C). Los datos incluyen un movimiento inusual de 1.850,00 USD a las 02:17 y suscripciones repetidas entre bancos, que sirven para probar las alertas y las recomendaciones.

## API Gateway (`api-gateway`) y servicio de identidad (Keycloak)

El gateway es la única entrada a la plataforma: http://localhost:8080. Los microservicios, las funciones, Vault y Keycloak no publican puertos. Usa Spring Cloud Gateway (WebFlux) con Java 21: como solo reenvía peticiones, el modelo no bloqueante atiende muchas conexiones con pocos hilos.

| Rutas | Destino | Quién puede entrar |
|---|---|---|
| `/v1/cuentas`, `/v1/movimientos`, `/v1/sincronizaciones` | `ms-cuentas` | Rol `cliente` con scope `cuentas` |
| `/v1/consentimientos` | `ms-consentimiento` | Rol `cliente` |
| `/v1/titular` | `ms-consentimiento` | Rol `cliente` con scope `titular`; solicitudes y auditoría también el rol `soporte` |
| `/v1/alertas`, `/v1/reglas` | `ms-alertas` | Rol `cliente` |
| `/v1/tablero` | `ms-recomendaciones` | Rol `cliente` |
| `/auth/realms/fintech`, `/auth/resources` | Keycloak | Público (inicio de sesión). La consola de administración y el realm maestro no pasan |

- **Validación del token.** Revisa firma, emisor, audiencia (`api-fintech`) y vigencia con las claves públicas de Keycloak, que quedan en memoria: no se llama a Keycloak en cada petición y, si se cae, quien ya inició sesión sigue trabajando mientras su token esté vigente.
- **Identidad.** Pone `X-Titular-Id` y `X-Rol` a partir del token y descarta las que envíe el cliente, para que nadie se haga pasar por otro titular. El token no se reenvía a los servicios. Agrega `X-Request-Id` para seguir una petición.
- **Límite de peticiones (Token Bucket en Redis).** Por usuario: 10 por segundo con ráfagas de 40, y 1 por segundo con ráfagas de 5 para sincronizar, porque llama a los bancos. En el inicio de sesión se limita por dirección IP. Al superarlo responde `429 LIMITE_SUPERADO` con `Retry-After`. El conteo está en Redis, así que sirve igual con varias réplicas; si Redis cae, se atiende sin límite.
- **Circuit Breaker por microservicio.** Si uno no responde, el gateway contesta `503 SERVICIO_NO_DISPONIBLE` y los demás siguen funcionando.
- **Bulkhead por microservicio.** Cada servicio puede tener hasta 200 peticiones a la vez en cada réplica del gateway. Si uno se pone lento, solo se llena su cupo y no deja sin recursos a los demás.
- **Sin estado.** No guarda sesiones ni accede a las bases de datos, así que se pueden agregar réplicas detrás del [balanceador](#réplicas-y-balanceador-haproxy).

**Keycloak** maneja el registro, las claves y las sesiones; la plataforma nunca ve la contraseña. Sus pantallas usan los colores, letras y textos de Multicuenta (`infra/keycloak-tema`), sin cambiar las plantillas de Keycloak. El realm se importa de `infra/keycloak/fintech-realm.json`:

- La web (`web-fintech`) y el móvil (`movil-fintech`) son clientes públicos que inician sesión con **Authorization Code y PKCE**.
- El token de acceso dura 5 minutos y el de refresco sirve una sola vez.
- El token de acceso lleva solo el identificador, los roles y los scopes; el nombre y el correo van en el token de identidad (minimización, LOPDP).
- Quien se registra recibe el rol `cliente` y confirma su correo. Después de 5 claves equivocadas la cuenta se bloquea por un tiempo.
- El servicio de consentimiento tiene su propio cliente (`ms-consentimiento`, *client credentials*) con un solo permiso: administrar usuarios, para borrar al titular cuando se atiende su solicitud de eliminación.
- Usuarios de desarrollo: `ana.cliente@correo.ec` (clave `Cliente.Dev2026`) y `sara.soporte@fintech.local` (clave `Soporte.Dev2026`, rol `soporte`). El cliente `pruebas-locales` permite a los scripts pedir un token con usuario y clave. Los tres son solo para el entorno local y se quitan al desplegar.

**Pruebas:** 41 pruebas con Redis 7.4 real, tokens firmados en la prueba y los servicios simulados con WireMock:

```
.\herramientas\probar-servicio.ps1 -Servicio api-gateway
```

## Servicio de cuentas (`ms-cuentas`)

Spring Boot 3.5 con Java 21. Integra los tres bancos, traduce sus respuestas a un modelo común (`SaldoBancario`, `MovimientoBancario`) y expone la API de cuentas, movimientos y sincronizaciones del contrato. Corre en Docker en el puerto 8081.

- **Adapter y Strategy.** Cada banco tiene su adaptador (`AdaptadorBancoA`, `AdaptadorBancoB`, `AdaptadorBancoC`) que implementa `AdaptadorBanco`; el `SelectorAdaptadorBanco` entrega el que corresponde a la cuenta. Agregar un banco es crear un adaptador más.
- **Circuit Breaker por banco (Resilience4j).** Cada adaptador está envuelto por un decorador (`AdaptadorBancoResiliente`) con su propio circuito y un reintento. El circuito de un banco se abre con 50 % de fallas en las últimas 10 llamadas (mínimo 5), queda abierto 30 s y luego prueba 3 llamadas. Si cae el banco B, los bancos A y C siguen funcionando. Cada llamada tiene un límite de 3 s.
- **Caché y respaldo.** El saldo se guarda 5 minutos en Redis (Cache-Aside) y mientras tanto no se consulta al banco. Si el banco no responde, su circuito está abierto o Vault no está disponible, se muestra el último saldo guardado en PostgreSQL con `fuenteSaldo: CACHE`. Si Redis falla, el servicio sigue sin caché.
- **Bandeja de salida (Transactional Outbox).** `MovimientoNuevo` y `DatosEliminados` se guardan en `evento_saliente` en la misma transacción que los datos. Un relevo los publica cada segundo, en orden, y los borra cuando RabbitMQ confirma que los recibió, para no conservar una copia de los movimientos. Si el broker cae, la sincronización sigue funcionando y los eventos salen cuando vuelve.
- **Eventos.** Cada movimiento nuevo se publica como `MovimientoNuevo` en el exchange `fm.movimientos`. El evento incluye el promedio de gasto de los 30 días anteriores para que el detector pueda comparar sin consultar otra base, y un `idEvento` para que los consumidores no lo procesen dos veces. No lleva el número de cuenta.
- **Errores homogéneos.** Los errores de los tres bancos se traducen a las mismas excepciones: banco no disponible (tiempo agotado, 5xx o circuito abierto), credenciales rechazadas, cuenta inexistente o respuesta inválida. La API responde con el esquema `Error` del contrato.
- **Idempotencia.** Un movimiento se identifica por la pareja cuenta e identificador del banco, única en la base. Repetir `POST /v1/cuentas` o `POST /v1/sincronizaciones` con la misma cabecera `Idempotency-Key` devuelve el resultado original. Para el banco C, que no entrega identificadores, se calcula uno estable con un hash de la fila.
- **LOPDP.** El número de cuenta se guarda cifrado por Vault, se busca por una huella HMAC-SHA256 y solo se muestra enmascarado (`****6789`). Al desvincular una cuenta se eliminan sus movimientos y su saldo en caché. El lector XML del banco B bloquea DOCTYPE y entidades externas (XXE).
- **Vault (motor Transit).** El servicio envía el número a Vault y recibe el valor cifrado con AES-256-GCM (`vault:v1:...`); las claves nunca salen de Vault ni están en el código o en variables de entorno. Se identifica con AppRole, recibe un token de una hora y su política solo le permite cifrar, descifrar y calcular la huella. La clave se puede rotar sin volver a cifrar lo guardado (`docker exec fm-vault sh /vault/arranque/rotar-clave.sh`). Si Vault no responde, los saldos salen de la caché o del último guardado, y vincular o sincronizar responde `503 SERVICIO_NO_DISPONIBLE`: nunca se guarda un número sin cifrar.
- **Consentimiento.** El servicio guarda una copia local de los consentimientos que publica el servicio de consentimiento, así decide sin llamarlo en cada operación y sigue funcionando si ese servicio cae. Vincular una cuenta o consultar su saldo exige el alcance `SALDOS` vigente para el banco; sin él responde `422 SIN_CONSENTIMIENTO` y no llama al banco. Los movimientos solo se traen con el alcance `MOVIMIENTOS` (minimización). La fecha de vigencia se revisa también localmente, aunque todavía no llegue el evento de vencimiento.
- **Revocación.** Al recibir `ConsentimientoRevocado` o `ConsentimientoVencido`, si ya no queda `SALDOS` vigente para ese banco se desvinculan sus cuentas y se borran sus movimientos y su saldo en caché; si solo se perdió `MOVIMIENTOS`, se borran los movimientos. Después publica `DatosEliminados` para que quede en la auditoría del titular. El consumidor es idempotente, acepta eventos fuera de orden (un estado terminado no se reabre) y, tras tres intentos fallidos, deja el mensaje en su cola `.dlq`.
- **Persistencia.** PostgreSQL (`fm_cuentas`) con esquema versionado en Flyway: `cuenta_vinculada`, `movimiento`, `sincronizacion`, `autorizacion_banco`, `evento_saliente` y `llave_idempotencia`.

| Endpoint | Uso |
|---|---|
| `GET /v1/cuentas` | Cuentas del titular con saldo, fuente del saldo y saldo consolidado |
| `POST /v1/cuentas` | Vincula una cuenta (confirma con el banco que existe) |
| `GET /v1/cuentas/{id}`, `DELETE /v1/cuentas/{id}` | Consulta o desvincula una cuenta |
| `GET /v1/cuentas/{id}/movimientos`, `GET /v1/movimientos` | Movimientos paginados, con filtros de fecha, banco y tipo |
| `POST /v1/sincronizaciones`, `GET /v1/sincronizaciones/{id}` | Sincroniza y devuelve el estado por banco (`COMPLETADA`, `BANCO_NO_DISPONIBLE`, `SIN_CONSENTIMIENTO`) y el general (`COMPLETADA`, `PARCIAL`, `FALLIDA`) |
| `GET /actuator/health`, `/actuator/circuitbreakers`, `/actuator/circuitbreakerevents`, `/actuator/prometheus` | Salud, estado de los circuitos y métricas |

El titular se identifica con la cabecera `X-Titular-Id`, que pone el API Gateway después de validar el token. El servicio no se expone fuera de la red interna.

**Pruebas:** 79 pruebas automáticas. Los adaptadores se prueban contra los mismos mappings de `bancos-simulados` que usa docker-compose, y las pruebas de integración usan PostgreSQL 17, Redis 7.4, RabbitMQ 4.1 y Vault 1.20 reales con Testcontainers. Se ejecutan dentro de Docker, sin instalar Java ni Maven:

```
.\herramientas\probar-servicio.ps1 -Servicio ms-cuentas
```

## Servicio de consentimiento (`ms-consentimiento`)

Spring Boot 3.5 con Java 21, en el puerto 8082. Registra las autorizaciones del titular para cada banco y atiende sus derechos sobre los datos personales (LOPDP).

- **Consentimiento específico.** Cada consentimiento es para un banco, una finalidad (`CONSOLIDAR_SALDOS`, `RECOMENDAR_AHORRO`, `DETECTAR_MOVIMIENTOS_INUSUALES`) y un alcance (`SALDOS`, `MOVIMIENTOS`), con vigencia máxima de 12 meses y aceptación expresa de los términos. Solo puede haber uno vigente por banco y finalidad.
- **Bandeja de salida (Transactional Outbox).** El cambio, su registro de auditoría y su evento se guardan en la misma transacción. Un relevo publica los eventos pendientes cada segundo, en orden, y solo los marca como publicados cuando RabbitMQ confirma que los recibió (*publisher confirms*). Si el broker cae, los eventos esperan en la tabla y salen cuando vuelve: una revocación nunca se pierde. Con varias réplicas, `FOR UPDATE SKIP LOCKED` reparte las filas sin publicar dos veces.
- **Vencimiento.** Una tarea programada revisa cada hora los consentimientos cuya fecha pasó, los marca `VENCIDO` y publica `ConsentimientoVencido`.
- **Derechos del titular.** Acceso (JSON) y portabilidad (CSV) con sus datos, consentimientos y cuentas; las cuentas las entrega el servicio de cuentas con un límite de 2 s, y si no responde la respuesta llega igual, marcada con la cabecera `X-Datos-Parciales`. Rectificación de nombre, correo y teléfono. Solicitudes de eliminación u oposición que atiende el rol soporte: una eliminación atendida revoca todos los consentimientos (el servicio de cuentas borra los datos bancarios), elimina los datos de contacto y borra al usuario en Keycloak. Si Keycloak no responde, el pedido queda en `cuenta_acceso_por_borrar` y se reintenta hasta completarlo.
- **Auditoría.** Cada consulta, exportación, cambio y revocación queda registrada con su actor (`titular`, `soporte:{id}`, `sistema` o `servicio-cuentas`). La tabla es de solo inserción: un *trigger* de PostgreSQL impide modificar o borrar registros. El titular ve también cuándo un analista consultó su auditoría.
- **Idempotencia.** `POST /v1/consentimientos` y `POST /v1/titular/solicitudes` aceptan la cabecera `Idempotency-Key`: si la app móvil reintenta, recibe el mismo recurso sin duplicarlo.

| Endpoint | Uso |
|---|---|
| `GET /v1/consentimientos`, `POST /v1/consentimientos` | Lista u otorga consentimientos |
| `GET /v1/consentimientos/{id}`, `DELETE /v1/consentimientos/{id}` | Consulta o revoca (202: el borrado en cuentas sigue de forma asíncrona) |
| `GET /v1/titular/datos?formato=json\|csv`, `PATCH /v1/titular/datos` | Acceso, portabilidad y rectificación |
| `GET /v1/titular/solicitudes`, `POST /v1/titular/solicitudes`, `PATCH /v1/titular/solicitudes/{id}` | Eliminación y oposición (atender: solo rol soporte) |
| `GET /v1/titular/auditoria` | Registro de accesos (el rol soporte indica `titularId`) |
| `GET /actuator/health`, `/actuator/prometheus` | Salud y métricas |

El rol llega en la cabecera `X-Rol` (`cliente` o `soporte`) junto a `X-Titular-Id`; ambas las pone el API Gateway a partir del token.

Esquema en Flyway (`fm_consentimiento`): `perfil_titular`, `consentimiento`, `solicitud`, `registro_auditoria`, `evento_saliente`, `llave_idempotencia` y `cuenta_acceso_por_borrar`.

**Pruebas:** 23 pruebas automáticas con PostgreSQL 17 y RabbitMQ 4.1 reales (Testcontainers) y el servicio de cuentas simulado con WireMock:

```
.\herramientas\probar-servicio.ps1 -Servicio ms-consentimiento
```

### Flujo de revocación

1. El titular revoca el consentimiento del banco B: `DELETE /v1/consentimientos/{id}` responde 202.
2. El servicio de consentimiento guarda la revocación, su auditoría y el evento en una sola transacción.
3. El relevo publica `ConsentimientoRevocado` en `fm.consentimientos` y espera la confirmación de RabbitMQ.
4. El servicio de cuentas lo recibe en `cuentas.consentimiento-revocado`, desvincula las cuentas del banco B y borra sus movimientos y su saldo en Redis.
5. Publica `DatosEliminados` con cuántas cuentas y movimientos borró.
6. El servicio de consentimiento lo registra en la auditoría del titular como `ELIMINACION` del actor `servicio-cuentas`, el servicio de alertas borra las alertas que salieron de esos movimientos y el servicio de recomendaciones borra su copia y vuelve a calcular.

## Funciones tipo Lambda (`funciones/`)

Las dos funciones usan Spring Cloud Function 4.3 (Spring Cloud 2025.0): la lógica es un solo `Function` o `Consumer` sin estado. Spring Cloud Stream lo conecta a RabbitMQ como disparador y `spring-cloud-function-web` lo expone también por HTTP. Usan las colas que ya existen en `definitions.json` y, tras tres intentos fallidos, RabbitMQ deja el mensaje en su cola `.dlq`.

**Función detectora (`fn-detector`, puerto 8084).** Recibe cada `MovimientoNuevo` de `detector.movimiento-nuevo` y, si es inusual, publica `MovimientoInusual` en `fm.alertas`. Solo analiza débitos y compara con el contexto de gasto que trae el evento, sin consultar bases de datos:

| Señal | Regla (configurable en `application.yml`) |
|---|---|
| `MONTO_ATIPICO` | El débito supera 3 veces el promedio de los 30 días anteriores (con al menos 3 débitos de historial) |
| `HORARIO_NOCTURNO` | El débito ocurrió entre las 00:00 y las 05:00, hora de Ecuador (no aplica si el banco informa solo la fecha, como el extracto CSV del banco C) |
| `MONTO_ELEVADO` | El débito es de 1.000 USD o más, aunque no haya historial |

El `idEvento` de salida se deriva del de entrada, así un reintento produce el mismo evento y el servicio de alertas lo descarta. También se invoca por HTTP dentro de la red interna: `POST http://fn-detector:8084/evaluarMovimiento` con un `MovimientoNuevo` responde `{"inusual": true|false, "evento": ...}` sin publicar nada.

**En AWS Lambda.** La imagen de la función detectora sirve sin cambios en Lambda: si encuentra la Runtime API de Lambda (`EjecucionLambda.java`) le pide los eventos a ella y no se conecta a RabbitMQ. Se comprueba con el [emulador oficial de AWS](https://github.com/aws/aws-lambda-runtime-interface-emulator), sin necesidad de una cuenta, y la integración continua lo repite en cada cambio:

```
.\herramientas\probar-lambda.ps1
```

El script invoca la función como lo hace la nube, comprueba que decide igual que en Docker y mide el arranque en frío. Para usarla en AWS faltaría conectar su cola como origen de eventos.

**Función notificadora (`fn-notificador`, puerto 8085).** Recibe `AlertaCreada` de `notificador.alerta-creada` y la entrega por los canales que eligió el usuario: push con la API de Expo (que entrega por FCM y APNs) y correo por SMTP. El evento trae los tokens push pero no el correo: la función lo pide al servicio de consentimiento (`GET /internal/v1/titulares/{id}/contacto`), que solo devuelve nombre y correo y registra la consulta en la auditoría del titular. Los canales son independientes: si falla el push igual sale el correo; solo si fallan todos se reintenta. En el entorno local el push va a `mensajeria-push` (WireMock, :8095) y el correo a Mailpit (bandeja en http://localhost:8025).

## Servicio de alertas (`ms-alertas`)

Spring Boot 3.5 con Java 21, en el puerto 8083.

- **Decisión.** Un `MovimientoInusual` con la señal `MONTO_ATIPICO` siempre genera alerta. Las reglas activas del usuario agregan motivos y eligen los canales: `MONTO_MAXIMO` (supera un límite), `HORARIO` (franja horaria, puede cruzar la medianoche) y `COMERCIO_NUEVO` (comercio que el usuario no ha reconocido). Si el usuario no tiene reglas, las señales de horario nocturno y monto elevado también generan alerta; si nada se cumple, el movimiento se descarta.
- **Aprendizaje.** Al marcar una alerta como `reconocida`, su comercio queda como conocido y la regla `COMERCIO_NUEVO` ya no lo marca.
- **Idempotent Consumer.** El `idEvento` es único en la tabla de alertas: un evento repetido no crea otra alerta.
- **Bandeja de salida.** La alerta y su `AlertaCreada` se guardan en la misma transacción; un relevo publica el evento con confirmación del broker y luego lo borra de `evento_saliente`, para no conservar una copia de la alerta si el titular revoca su permiso.
- **LOPDP.** Limitación de finalidad: guarda una copia local de los consentimientos con finalidad `DETECTAR_MOVIMIENTOS_INUSUALES` (estado transportado por eventos) y solo crea alertas de los bancos que la tienen vigente con alcance `MOVIMIENTOS`; los demás movimientos inusuales se descartan sin guardar nada. Si el titular retira ese permiso, o llega `DatosEliminados`, borra las alertas de ese banco. `AlertaCreada` no lleva el correo ni números de cuenta.

| Endpoint | Uso |
|---|---|
| `GET /v1/alertas?leida=`, `PATCH /v1/alertas/{id}` | Bandeja de alertas; marcar como leída o reconocida |
| `POST /v1/alertas/dispositivos` | Registra el token push del móvil (409 si ya existe). Un teléfono avisa solo a la última persona que lo registró |
| `GET /v1/reglas`, `POST /v1/reglas`, `PUT /v1/reglas/{id}`, `DELETE /v1/reglas/{id}` | Reglas de alerta del usuario |

**Pruebas:** 18 pruebas en el servicio de alertas, 10 en la función detectora y 6 en la notificadora (RabbitMQ y PostgreSQL reales con Testcontainers, WireMock y un servidor SMTP de prueba):

```
.\herramientas\probar-servicio.ps1 -Servicio ms-alertas
.\herramientas\probar-servicio.ps1 -Servicio fn-detector
.\herramientas\probar-servicio.ps1 -Servicio fn-notificador
```

### Flujo de una alerta

1. El servicio de cuentas sincroniza y publica `MovimientoNuevo` por cada movimiento nuevo.
2. La función detectora lo evalúa y, si es inusual, publica `MovimientoInusual` con sus señales.
3. El servicio de alertas aplica las reglas del usuario, guarda la alerta y publica `AlertaCreada`.
4. La función notificadora envía el push a los dispositivos del usuario y el correo a la dirección que le da el servicio de consentimiento.

## Servicio de recomendaciones (`ms-recomendaciones`)

Spring Boot 3.5 con Java 21, en el puerto 8086. Alimenta el tablero con los gastos del mes por categoría y con recomendaciones de ahorro calculadas a partir de los movimientos de todos los bancos del titular.

- **Limitación de finalidad (LOPDP).** Guarda una copia local de los consentimientos con finalidad `RECOMENDAR_AHORRO` (estado transportado por eventos) y solo usa los movimientos de los bancos que la tienen vigente con alcance `MOVIMIENTOS`. Si el titular la revoca, o si el servicio de cuentas publica `DatosEliminados`, borra los movimientos de ese banco y las recomendaciones que dependían de ellos. Un movimiento que llega después de la revocación se descarta.
- **Minimización y retención.** No guarda número de cuenta ni descripción del banco, solo fecha, monto, comercio y categoría. Los movimientos se borran a los 90 días, y los que nunca recibieron un consentimiento para esta finalidad, a las 24 horas.
- **Motor con Strategy.** Cada estrategia (`EstrategiaRecomendacion`) analiza los últimos 30 días hasta el movimiento más reciente:

| Estrategia | Cuándo recomienda | Ahorro estimado |
|---|---|---|
| `SUSCRIPCION_DUPLICADA` | La misma suscripción se cobra en dos o más bancos (algo que solo una plataforma multicuenta puede ver) | Todos los cobros menos el más caro |
| `GASTO_RECURRENTE` | Tres o más suscripciones, o cinco o más compras pequeñas (menos de 15 USD) en categorías discrecionales | La suscripción más barata, o la mitad de las compras pequeñas |
| `META_AHORRO` | Ingresos de al menos 100 USD: si ahorra menos del 20 %, cuánto recortar; si ya lo alcanza, separar el 20 % apenas cobra. Los débitos mayores que la mitad de los ingresos se tratan como extraordinarios y no cuentan | Lo que falta para la meta, o el 20 % de los ingresos |

- **Recálculo por lotes.** Los consumidores no calculan: marcan al titular en `recalculo_pendiente` y una tarea cada 2 s lo procesa con `FOR UPDATE SKIP LOCKED`. Una sincronización con 25 movimientos produce un solo recálculo, y varias réplicas no recalculan al mismo titular. Las recomendaciones que el titular aceptó o descartó conservan su estado.
- **Caché de gastos (Cache-Aside).** Los gastos del mes se guardan en Redis 10 minutos (un hash por titular y un campo por mes) y se invalidan después del commit de cada recálculo. La cabecera `X-Cache` indica `HIT` o `MISS`. Si Redis falla, se calcula desde PostgreSQL.
- **Idempotent Consumer.** `idEvento` y `movimientoId` son únicos; un evento repetido no cambia nada.

| Endpoint | Uso |
|---|---|
| `GET /v1/tablero/recomendaciones` | Recomendaciones vigentes (nuevas y aceptadas), de mayor a menor ahorro |
| `PATCH /v1/tablero/recomendaciones/{id}` | Aceptar o descartar una recomendación |
| `GET /v1/tablero/gastos?mes=AAAA-MM` | Gastos del mes por categoría con su porcentaje |

**Pruebas:** 28 pruebas (clasificador, motor con los datos de los tres bancos simulados y flujo por RabbitMQ con PostgreSQL, Redis y RabbitMQ reales):

```
.\herramientas\probar-servicio.ps1 -Servicio ms-recomendaciones
```

## Aplicación web (`aplicaciones/web`)

React 19 con TypeScript y Vite, servida por nginx en http://localhost:3000. Muestra las cuentas de todos los bancos como una libreta: un renglón por movimiento, y lo inusual que el titular aún no reconoce queda resaltado.

| Página | Qué hace |
|---|---|
| Libreta | Saldo total con los movimientos por revisar, cuentas, últimos movimientos, gastos por categoría y recomendaciones de ahorro |
| Movimientos | Todos los movimientos con filtros por banco, tipo y fechas |
| Alertas | Reconocer un movimiento o saber qué hacer si no es propio; reglas de aviso |
| Bancos | Conectar un banco, dar o retirar cada permiso y desvincular cuentas |
| Mis datos | Contacto, descarga en CSV o JSON, solicitudes y registro de quién vio los datos |
| Solicitudes y Auditoría | Solo para el rol `soporte` |

- **Inicio de sesión.** Authorization Code con PKCE contra Keycloak. Los tokens viven solo en la memoria de la página, nunca en el almacenamiento del navegador; al recargar, la sesión se recupera con Keycloak sin volver a pedir la clave.
- **Contrato primero.** Los tipos de TypeScript se generan del contrato OpenAPI (`npm run tipos`): si la API cambia, la web no compila hasta ajustarse.
- **Tolerante a fallos.** Cada parte de la pantalla se carga por separado: si cae un servicio, solo esa parte lo avisa. Los reintentos usan `Idempotency-Key`, así no duplican nada. Si un banco no responde se muestra el último saldo con su hora.
- **Privacidad (LOPDP).** Al conectar un banco solo viene marcado el permiso indispensable; cada finalidad se autoriza aparte y antes de retirarla se explica qué datos se borran.
- **Seguridad.** La política CSP solo permite ejecutar código propio y conectarse con el gateway. La imagen corre sin privilegios y no guarda ninguna clave.
- **Accesibilidad.** Se usa con teclado y lector de pantalla, se adapta al móvil y ningún dato depende solo del color.

**Pruebas:** 26 pruebas (cliente de la API, conexión de un banco, alertas, roles, permisos y fallas de servicios) con el gateway simulado por MSW. Se ejecutan, junto con el análisis del código, al construir la imagen: si algo falla, la imagen no se crea. `herramientas/probar-web.ps1` comprueba la aplicación publicada y que una eliminación atendida borre también al usuario de Keycloak:

```
.\herramientas\probar-web.ps1
```

## Aplicación móvil (`aplicaciones/movil`)

React Native con Expo (SDK 58) y TypeScript, para iPhone y Android con el mismo código. Es para los titulares: tiene las mismas funciones que la web, menos la vista de soporte, y suma los avisos en el teléfono.

- **Inicio de sesión.** Authorization Code con PKCE en el navegador del sistema: la aplicación nunca ve la clave. En el teléfono solo se guarda el token de refresco, cifrado en el llavero de iOS o el Keystore de Android; el de acceso vive en memoria. Como el de refresco sirve una sola vez, las peticiones que vencen juntas comparten la misma renovación.
- **Contrato primero.** Sus tipos se generan del mismo contrato OpenAPI que los de la web, y habla con la misma entrada: el API Gateway.
- **Avisos en el teléfono.** El permiso se pide cuando el titular toca «Activar avisos», y el dispositivo se registra en el servicio de alertas. En el entorno local el servicio de push es simulado, así que el propio teléfono muestra la alerta cuando la encuentra, con la aplicación abierta. Para recibirla también con la aplicación cerrada se configura un proyecto de Expo (`extra.eas.projectId` en `app.json`); el servidor no cambia.
- **Tolerante a fallos.** Cada parte se carga por separado, los reintentos usan `Idempotency-Key` y sin conexión la sesión se conserva.

Para abrirla en un teléfono hace falta la aplicación gratuita **Expo Go** y que el teléfono y la computadora estén en la misma red Wi-Fi. El script levanta el servidor de Expo en Docker (no hay que instalar Node), hace que la plataforma responda en la dirección de la red y muestra el código QR:

```
.\herramientas\abrir-movil.ps1
.\herramientas\abrir-movil.ps1 -Cerrar
```

En un iPhone, Expo Go exige además que el teléfono y la computadora usen la misma cuenta gratuita de Expo. El script abre la página de Expo la primera vez y guarda la sesión en un volumen de Docker, fuera del repositorio; en Android no hace falta.

El segundo comando vuelve a dejar la plataforma en `localhost`, que es lo que esperan los demás scripts de prueba.

**Pruebas:** 23 pruebas (sesión y renovación del token, conexión de un banco, avisos y pantallas) con Jest y React Native Testing Library. Se ejecutan al construir la imagen del servidor de desarrollo y en la integración continua.

## Monitoreo (Prometheus, Alertmanager y Grafana)

Prometheus lee cada 10 segundos las métricas que ya publican los cinco servicios y las dos funciones, además de Keycloak y RabbitMQ. Grafana las muestra en un tablero y Alertmanager avisa por correo, que en el entorno local llega a Mailpit.

| Dirección | Contenido |
|---|---|
| http://localhost:3001 | Tablero «Plataforma Multicuenta», se ve sin iniciar sesión y solo para lectura |
| http://localhost:9090/alerts | Estado de cada alerta |
| http://localhost:8025 | Correos con los avisos |

Las tres direcciones responden solo en este equipo. Las métricas no llevan datos personales: usan la ruta, el servicio, el banco o la cola, nunca el titular.

El tablero tiene cinco partes: estado de los servicios y alertas activas, entrada (peticiones, percentil 95 y rechazos por ruta), circuito y llamadas de cada banco, mensajes en las colas y recursos de cada servicio.

| Alerta | Cuándo avisa | Qué significa |
|---|---|---|
| `ServicioCaido` | Un servicio no responde durante 30 s | Los demás siguen atendiendo |
| `CircuitoDeBancoAbierto` | El circuito de un banco lleva 10 s abierto o en prueba | Los usuarios ven el último saldo guardado |
| `MensajesFallidos` | Hay mensajes en una cola `.dlq` durante 30 s | Un evento agotó sus intentos y hay que revisarlo |
| `ColaAcumulada` | Más de 100 mensajes en espera durante 1 min | El servicio que consume la cola necesita réplicas |
| `ErroresEnLaEntrada` | Más del 5 % de las peticiones termina en 5xx | Falla una ruta del gateway |
| `EntradaLenta` | El percentil 95 de las consultas correctas de una ruta pasa de 1 s | Hay que revisar la caché, la base o las réplicas |

Cada servicio, banco o cola tiene su propio aviso, y otro correo confirma cuando el problema se resuelve. Las alertas tienen pruebas (`infra/monitoreo/prometheus/reglas-prueba.yml`) que se ejecutan en la integración continua.

`herramientas/probar-monitoreo.ps1` comprueba que se lean los nueve objetivos, deja al banco B sin responder y apaga el servicio de recomendaciones. Verifica que lleguen los dos avisos, que el usuario siga viendo su saldo y que las alertas terminen solas:

```
.\herramientas\probar-monitoreo.ps1
```

## Réplicas y balanceador (HAProxy)

`docker-compose.escala.yml` agrega un balanceador y dos réplicas del gateway, del servicio de alertas y del de recomendaciones:

```
docker compose -f docker-compose.yml -f docker-compose.escala.yml up -d
```

Cada servicio escala por separado. Por ejemplo, para que solo recomendaciones tenga tres:

```
docker compose -f docker-compose.yml -f docker-compose.escala.yml up -d --no-recreate --scale ms-recomendaciones=3
```

- **Balanceo.** HAProxy es la entrada en http://localhost:8080 y reparte por turnos (*round robin*) entre las réplicas del gateway. El gateway llega a alertas y recomendaciones por el mismo balanceador, dentro de la red interna.
- **Descubrimiento.** Las réplicas se buscan en el DNS de Docker: al agregar o quitar una no se cambia ningún archivo ni se reinicia nada.
- **Salud.** Cada 2 segundos se revisa cada réplica. La que falla dos veces seguidas deja de recibir peticiones y vuelve a entrar sola cuando se recupera. Si una cae a mitad de una consulta, el balanceador la repite en otra; lo que modifica datos no se repite.
- **Por qué funciona con varias réplicas.** Ninguna guarda sesión. El límite de peticiones y la caché están en Redis, los consumidores de RabbitMQ descartan los eventos repetidos y las tareas programadas toman filas distintas con `SKIP LOCKED`.
- **Dirección real del usuario.** El límite del inicio de sesión se cuenta por dirección IP. El balanceador escribe la verdadera en `X-Forwarded-For` y descarta la que declare el cliente.
- **Monitoreo.** Con réplicas, Prometheus lee cada una por separado y hay dos alertas más: `SinReplicaDeRespaldo`, cuando queda una sola sana, y `SinReplicas`, cuando no queda ninguna. En Grafana está el tablero «Réplicas y balanceador», y en http://localhost:8404 el estado que ve HAProxy. Las dos direcciones responden solo en este equipo.

`herramientas/probar-replicas.ps1` comprueba el reparto, que el límite de peticiones sea uno solo, que no se repitan alertas con dos consumidores, que un titular siga consultando mientras se apagan de golpe un gateway y una réplica de recomendaciones, y que se pueda escalar un servicio sin tocar los demás:

```
.\herramientas\probar-replicas.ps1
```

Para volver a una réplica de cada servicio: `docker compose up -d --remove-orphans`.

## Pruebas de carga (k6)

`herramientas/probar-carga.ps1` mide la plataforma con muchos titulares a la vez. Cada uno tiene su usuario, sus tres cuentas y su token, y abre la libreta como lo hacen la web y el móvil: cinco consultas en paralelo cada segundo. Compara una réplica con dos, apaga dos réplicas en plena carga y mide cuánto ayuda la caché:

```
.\herramientas\probar-carga.ps1
```

Los resultados y lo que se aprendió de ellos están en [`docs/pruebas-de-carga.md`](docs/pruebas-de-carga.md).

## Integración y despliegue continuo (GitHub Actions)

`.github/workflows/ci.yml` se ejecuta en cada cambio de `main` y en cada *pull request*:

1. **Pruebas en paralelo**, una tarea por pieza: los cinco servicios y las dos funciones con Maven y Testcontainers (PostgreSQL, RabbitMQ, Redis y Vault reales), y la web y el móvil con Node. En las dos aplicaciones se comprueba además que sus tipos correspondan al contrato OpenAPI, y la móvil se compila para iOS y Android. También se validan los archivos de `docker-compose` y el balanceador, se prueban las alertas del monitoreo y se invoca la función detectora en el emulador de AWS Lambda.
2. **Imágenes**: solo si todo lo anterior pasa, se construye la imagen de cada servicio, función y de la web.
3. **Publicación** (solo en `main`): las imágenes se suben a Docker Hub como `<usuario>/fintech-<pieza>` con tres etiquetas: su versión, el commit del que salieron (`sha-…`), que sirve para volver a una versión anterior, y `latest`.
4. **Despliegue de prueba**: en un equipo limpio, `herramientas/desplegar.ps1` levanta la plataforma completa con las imágenes recién publicadas y `herramientas/probar-flujo-completo.ps1` la recorre de punta a punta. Si algo falla, el cambio queda marcado en rojo.
5. **Despliegue en el equipo de la demostración**: se lanza con el mismo `desplegar.ps1`, porque GitHub no puede entrar a un computador personal.

Para activar la publicación:

1. En Docker Hub: *Account settings → Personal access tokens → Generate new token*, con permiso *Read & Write*.
2. En GitHub: *Settings → Secrets and variables → Actions*. En *Variables* se crea `DOCKERHUB_USUARIO` con el nombre de usuario de Docker Hub, y en *Secrets* se crea `DOCKERHUB_TOKEN` con el token.
3. En *Actions → CI → Run workflow* se ejecuta de nuevo.

Sin esos dos valores el flujo prueba y construye igual, pero no publica. El token nunca queda en el repositorio ni en los registros.

## Prueba de seguridad

`herramientas/probar-seguridad.ps1` revisa la entrada a la plataforma: inicia sesión con las mismas pantallas que usa el navegador (Authorization Code con PKCE), comprueba el contenido y la duración del token, que uno alterado se rechaza, que no se puede suplantar a otro titular, los permisos de `cliente` y `soporte`, el límite de peticiones, el bloqueo por claves equivocadas, los orígenes web permitidos y que ningún servicio interno sea accesible desde fuera.

```
.\herramientas\probar-seguridad.ps1
```

## Prueba del flujo completo

Con todos los contenedores levantados, `herramientas/probar-flujo-completo.ps1` crea un usuario en Keycloak, entra por el API Gateway como la web o el móvil y recorre todas las colas: otorga cinco consentimientos (el banco B solo para recomendar ahorro), vincula las cuentas de los tres bancos, comprueba en la base que sus números quedaron cifrados por Vault, las sincroniza, espera la alerta del débito de 1.850,00 USD con su push y su correo y comprueba que el banco B, sin permiso para detectar, no genera alertas, comprueba las cuatro recomendaciones y la caché de gastos, revoca el banco B y verifica que cuentas, recomendaciones, gastos y auditoría reflejan el borrado. Al final revisa en la API de RabbitMQ que no queden mensajes en proceso ni en las colas `.dlq`.

```
.\herramientas\probar-flujo-completo.ps1
```

## Prueba de caídas

`herramientas/probar-caidas.ps1` comprueba la disponibilidad apagando contenedores mientras la plataforma trabaja:

| Caída | Qué debe pasar |
|---|---|
| RabbitMQ | La sincronización responde 202, sus 10 eventos esperan en `evento_saliente` y al volver se publican todos; la alerta de 1.850,00 USD llega igual |
| Vault | Los saldos se siguen mostrando y vincular una cuenta responde 503; al volver se desbloquea solo y las claves siguen ahí |
| Keycloak | Quien ya inició sesión sigue usando la plataforma mientras su token esté vigente (5 minutos); al volver, los usuarios siguen ahí |
| Redis | Se atiende igual, sin caché y sin límite de peticiones |
| Servicio de recomendaciones | El tablero responde 503 y las cuentas y alertas siguen funcionando; al volver se recupera solo |

```
.\herramientas\probar-caidas.ps1
```

## Ejecución

Requisitos: Docker Desktop en ejecución.

```
docker compose up -d --build
docker compose ps
```

Eso compila las imágenes en el equipo. Para desplegar las que ya probó y publicó la integración continua, sin compilar nada:

```
docker compose -f docker-compose.yml -f docker-compose.hub.yml up -d
```

`herramientas/desplegar.ps1` hace lo mismo y comprueba que cada contenedor venga de Docker Hub y de qué commit salió. Con `-Version sha-…` se despliega un cambio anterior.

La aplicación web queda en http://localhost:3000, el API Gateway en http://localhost:8080, los correos enviados en http://localhost:8025 (Mailpit) y el tablero de monitoreo en http://localhost:3001. Si la base de datos se creó antes de agregar Keycloak, primero se crea la suya:

```
docker compose up -d --wait postgres
docker exec fm-postgres bash /docker-entrypoint-initdb.d/01-bases-por-servicio.sh
```

Si el realm de Keycloak ya se había importado, los cambios posteriores se aplican así (`abrir-movil.ps1` lo hace solo si hace falta):

```
docker exec fm-keycloak bash /opt/keycloak/data/import/actualizar-realm.sh
```

Para depurar un microservicio directamente, `docker-compose.puertos.yml` publica sus puertos (8081 a 8086) y la consola de Keycloak (8180) solo en este equipo:

```
docker compose -f docker-compose.yml -f docker-compose.puertos.yml up -d
```

Verificación de toda la infraestructura (PowerShell, desde la raíz del repositorio):

```
.\herramientas\verificar-infra.ps1
```

Caída simulada de un banco para probar el Circuit Breaker, y su restauración:

```
.\herramientas\simular-caida-banco.ps1 -Banco b
.\herramientas\restaurar-banco.ps1 -Banco b
```

Panel de RabbitMQ: http://localhost:15672 (usuario `fintech`, clave `fintech_dev`).

Las credenciales son solo de desarrollo local. Para cambiarlas se copia `.env.example` como `.env`. También es solo local que la llave de desbloqueo de Vault quede en su volumen (`vault-datos`): en la nube la guarda el servicio de claves del proveedor (*auto-unseal*) y la conexión va con TLS.
