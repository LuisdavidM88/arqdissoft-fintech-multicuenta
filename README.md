# Plataforma Fintech Multicuenta

Plataforma que permite a cada usuario monitorear varias cuentas bancarias desde una sola interfaz, web y móvil, con recomendaciones automáticas de ahorro y alertas de movimientos inusuales. Integra APIs bancarias con formatos distintos y trata los datos personales conforme a la LOPDP.

**Diseño y Arquitectura de Software · UDLA** · David Morales

## Arquitectura

- Modelo C4 en IcePanel: [Nivel 1 · Contexto](https://s.icepanel.io/NB1pZ0su9uGM7r/A8Um), [Nivel 2 · Contenedores](https://s.icepanel.io/NB1pZ0su9uGM7r/HnJk), [Nivel 3 · Servicio de cuentas](https://s.icepanel.io/NB1pZ0su9uGM7r/DWme), [Nivel 3 · Servicio de consentimiento](https://s.icepanel.io/NB1pZ0su9uGM7r/G8Nz), [Nivel 3 · Servicio de alertas](https://s.icepanel.io/NB1pZ0su9uGM7r/3Tvl), [Nivel 3 · Servicio de recomendaciones](https://s.icepanel.io/NB1pZ0su9uGM7r/O9Kg)
- Contrato de la API en SwaggerHub: [fintech-multicuenta 1.0.0](https://app.swaggerhub.com/apis-docs/udla-3d2/fintech-multicuenta/1.0.0) (copia en [`docs/api`](docs/api/fintech-multicuenta-openapi.yaml))

## Estructura del repositorio

| Carpeta | Contenido |
|---|---|
| [`infra/postgres`](infra/postgres) | Script que crea una base y un usuario por microservicio |
| [`infra/rabbitmq`](infra/rabbitmq) | Exchanges, colas *quorum* y colas de mensajes fallidos (DLQ) |
| [`services/ms-cuentas`](services/ms-cuentas) | Servicio de cuentas: adaptadores de los tres bancos con Circuit Breaker, caché, eventos y API REST |
| [`services/ms-consentimiento`](services/ms-consentimiento) | Servicio de consentimiento: autorizaciones por banco, derechos del titular y auditoría (LOPDP) |
| [`bancos-simulados`](bancos-simulados) | Los tres bancos externos simulados con WireMock |
| [`herramientas`](herramientas) | Scripts para verificar la infraestructura, simular la caída de un banco y ejecutar las pruebas de un servicio |
| [`docs/api`](docs/api) | Contrato OpenAPI del API Gateway |

## Capas de datos y mensajería

| Servicio | Imagen | Puerto | Uso |
|---|---|---|---|
| PostgreSQL | `postgres:17-alpine` | 5432 | Bases `fm_cuentas`, `fm_consentimiento`, `fm_alertas` y `fm_recomendaciones`, cada una con su propio usuario |
| Redis | `redis:7.4-alpine` | 6379 | Caché del último saldo de cada cuenta (política `volatile-lru`) |
| RabbitMQ | `rabbitmq:4.1-management-alpine` | 5672 y 15672 | Eventos entre servicios con publicación y suscripción |

**Eventos en RabbitMQ**

| Exchange | Clave de enrutamiento | Cola suscriptora |
|---|---|---|
| `fm.movimientos` | `movimiento.nuevo` | `recomendaciones.movimiento-nuevo`, `detector.movimiento-nuevo` |
| `fm.alertas` | `movimiento.inusual` | `alertas.movimiento-inusual` |
| `fm.alertas` | `alerta.creada` | `notificador.alerta-creada` |
| `fm.consentimientos` | `consentimiento.otorgado` | `cuentas.consentimiento-otorgado` |
| `fm.consentimientos` | `consentimiento.revocado`, `consentimiento.vencido` | `cuentas.consentimiento-revocado` |
| `fm.consentimientos` | `datos.eliminados` | `consentimiento.datos-eliminados` |

Cada cola es de tipo *quorum* con un límite de 5 entregas. Si un mensaje falla 5 veces pasa a su cola `.dlq` a través del exchange `fm.dlx`, así un mensaje defectuoso no bloquea a los demás.

## Bancos simulados

Cada banco expone sus datos con un formato y una autenticación diferentes, como ocurriría con APIs bancarias reales. Son simulaciones con datos ficticios.

| Banco | Puerto | Formato | Autenticación | Rutas |
|---|---|---|---|---|
| Banco A | 8091 | JSON (REST) | OAuth2, credenciales de cliente | `POST /oauth/token`, `GET /api/v2/accounts/{cuenta}/balance`, `GET /api/v2/accounts/{cuenta}/transactions` |
| Banco B | 8092 | XML, decimales con coma y fechas `dd/MM/yyyy` | Encabezado `X-Api-Key` | `GET /bancob/servicios/saldo?cuenta=`, `GET /bancob/servicios/movimientos?cuenta=` |
| Banco C | 8093 | Extracto CSV separado por `;` | Básica | `GET /extractos/{cuenta}.csv` |

Cuentas de prueba: `2200456789` (Banco A), `0457812390` (Banco B) y `7788001122` (Banco C). Los datos incluyen un movimiento inusual de 1.850,00 USD a las 02:17 y suscripciones repetidas entre bancos, que sirven para probar las alertas y las recomendaciones.

## Servicio de cuentas (`ms-cuentas`)

Spring Boot 3.5 con Java 21. Integra los tres bancos, traduce sus respuestas a un modelo común (`SaldoBancario`, `MovimientoBancario`) y expone la API de cuentas, movimientos y sincronizaciones del contrato. Corre en Docker en el puerto 8081.

- **Adapter y Strategy.** Cada banco tiene su adaptador (`AdaptadorBancoA`, `AdaptadorBancoB`, `AdaptadorBancoC`) que implementa `AdaptadorBanco`; el `SelectorAdaptadorBanco` entrega el que corresponde a la cuenta. Agregar un banco es crear un adaptador más.
- **Circuit Breaker por banco (Resilience4j).** Cada adaptador está envuelto por un decorador (`AdaptadorBancoResiliente`) con su propio circuito y un reintento. El circuito de un banco se abre con 50 % de fallas en las últimas 10 llamadas (mínimo 5), queda abierto 30 s y luego prueba 3 llamadas. Si cae el banco B, los bancos A y C siguen funcionando. Cada llamada tiene un límite de 3 s.
- **Caché y respaldo.** El saldo se guarda 5 minutos en Redis (Cache-Aside) y mientras tanto no se consulta al banco. Si el banco no responde o su circuito está abierto, se muestra el último saldo guardado en PostgreSQL con `fuenteSaldo: CACHE`. Si Redis falla, el servicio sigue sin caché.
- **Eventos.** Cada movimiento nuevo se publica como `MovimientoNuevo` en el exchange `fm.movimientos`, solo después de confirmarse la transacción. El evento incluye el promedio de gasto de los 30 días anteriores para que el detector pueda comparar sin consultar otra base, y un `idEvento` para que los consumidores no lo procesen dos veces. No lleva el número de cuenta.
- **Errores homogéneos.** Los errores de los tres bancos se traducen a las mismas excepciones: banco no disponible (tiempo agotado, 5xx o circuito abierto), credenciales rechazadas, cuenta inexistente o respuesta inválida. La API responde con el esquema `Error` del contrato.
- **Idempotencia.** Un movimiento se identifica por la pareja cuenta e identificador del banco, única en la base. Para el banco C, que no entrega identificadores, se calcula uno estable con un hash de la fila.
- **LOPDP.** El número de cuenta se guarda cifrado con AES-256-GCM, se busca por una huella HMAC-SHA256 y solo se muestra enmascarado (`****6789`). Al desvincular una cuenta se eliminan sus movimientos y su saldo en caché. El lector XML del banco B bloquea DOCTYPE y entidades externas (XXE).
- **Consentimiento.** El servicio guarda una copia local de los consentimientos que publica el servicio de consentimiento, así decide sin llamarlo en cada operación y sigue funcionando si ese servicio cae. Vincular una cuenta o consultar su saldo exige el alcance `SALDOS` vigente para el banco; sin él responde `422 SIN_CONSENTIMIENTO` y no llama al banco. Los movimientos solo se traen con el alcance `MOVIMIENTOS` (minimización). La fecha de vigencia se revisa también localmente, aunque todavía no llegue el evento de vencimiento.
- **Revocación.** Al recibir `ConsentimientoRevocado` o `ConsentimientoVencido`, si ya no queda `SALDOS` vigente para ese banco se desvinculan sus cuentas y se borran sus movimientos y su saldo en caché; si solo se perdió `MOVIMIENTOS`, se borran los movimientos. Después publica `DatosEliminados` para que quede en la auditoría del titular. El consumidor es idempotente, acepta eventos fuera de orden (un estado terminado no se reabre) y, tras tres intentos fallidos, deja el mensaje en su cola `.dlq`.
- **Persistencia.** PostgreSQL (`fm_cuentas`) con esquema versionado en Flyway: `cuenta_vinculada`, `movimiento`, `sincronizacion` y `autorizacion_banco`.

| Endpoint | Uso |
|---|---|
| `GET /v1/cuentas` | Cuentas del titular con saldo, fuente del saldo y saldo consolidado |
| `POST /v1/cuentas` | Vincula una cuenta (confirma con el banco que existe) |
| `GET /v1/cuentas/{id}`, `DELETE /v1/cuentas/{id}` | Consulta o desvincula una cuenta |
| `GET /v1/cuentas/{id}/movimientos`, `GET /v1/movimientos` | Movimientos paginados, con filtros de fecha, banco y tipo |
| `POST /v1/sincronizaciones`, `GET /v1/sincronizaciones/{id}` | Sincroniza y devuelve el estado por banco (`COMPLETADA`, `BANCO_NO_DISPONIBLE`, `SIN_CONSENTIMIENTO`) y el general (`COMPLETADA`, `PARCIAL`, `FALLIDA`) |
| `GET /actuator/health`, `/actuator/circuitbreakers`, `/actuator/circuitbreakerevents`, `/actuator/prometheus` | Salud, estado de los circuitos y métricas |

El titular se identifica con la cabecera `X-Titular-Id`, que en el despliegue completo pone el API Gateway después de validar el token. El servicio no se expone directamente a Internet.

Limitación conocida: si RabbitMQ no está disponible justo al confirmar una sincronización, el evento `MovimientoNuevo` (o `DatosEliminados`) se registra como error y se pierde. El servicio de consentimiento ya usa una bandeja de salida (*outbox*) para sus eventos; la misma mejora queda prevista aquí.

**Pruebas:** 69 pruebas automáticas. Los adaptadores se prueban contra los mismos mappings de `bancos-simulados` que usa docker-compose, y las pruebas de integración usan PostgreSQL 17, Redis 7.4 y RabbitMQ 4.1 reales con Testcontainers. Se ejecutan dentro de Docker, sin instalar Java ni Maven:

```
.\herramientas\probar-servicio.ps1 -Servicio ms-cuentas
```

## Servicio de consentimiento (`ms-consentimiento`)

Spring Boot 3.5 con Java 21, en el puerto 8082. Registra las autorizaciones del titular para cada banco y atiende sus derechos sobre los datos personales (LOPDP).

- **Consentimiento específico.** Cada consentimiento es para un banco, una finalidad (`CONSOLIDAR_SALDOS`, `RECOMENDAR_AHORRO`, `DETECTAR_MOVIMIENTOS_INUSUALES`) y un alcance (`SALDOS`, `MOVIMIENTOS`), con vigencia máxima de 12 meses y aceptación expresa de los términos. Solo puede haber uno vigente por banco y finalidad.
- **Bandeja de salida (Transactional Outbox).** El cambio, su registro de auditoría y su evento se guardan en la misma transacción. Un relevo publica los eventos pendientes cada segundo, en orden, y solo los marca como publicados cuando RabbitMQ confirma que los recibió (*publisher confirms*). Si el broker cae, los eventos esperan en la tabla y salen cuando vuelve: una revocación nunca se pierde. Con varias réplicas, `FOR UPDATE SKIP LOCKED` reparte las filas sin publicar dos veces.
- **Vencimiento.** Una tarea programada revisa cada hora los consentimientos cuya fecha pasó, los marca `VENCIDO` y publica `ConsentimientoVencido`.
- **Derechos del titular.** Acceso (JSON) y portabilidad (CSV) con sus datos, consentimientos y cuentas; las cuentas las entrega el servicio de cuentas con un límite de 2 s, y si no responde la respuesta llega igual, marcada con la cabecera `X-Datos-Parciales`. Rectificación de nombre, correo y teléfono. Solicitudes de eliminación u oposición que atiende el rol soporte: una eliminación atendida revoca todos los consentimientos (el servicio de cuentas borra los datos bancarios) y elimina los datos de contacto.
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

El rol llega en la cabecera `X-Rol` (`cliente` o `soporte`) junto a `X-Titular-Id`; en el despliegue completo ambas las pone el API Gateway a partir del token.

Esquema en Flyway (`fm_consentimiento`): `perfil_titular`, `consentimiento`, `solicitud`, `registro_auditoria`, `evento_saliente` y `llave_idempotencia`.

**Pruebas:** 18 pruebas automáticas con PostgreSQL 17 y RabbitMQ 4.1 reales (Testcontainers) y el servicio de cuentas simulado con WireMock:

```
.\herramientas\probar-servicio.ps1 -Servicio ms-consentimiento
```

### Flujo de revocación

1. El titular revoca el consentimiento del banco B: `DELETE /v1/consentimientos/{id}` responde 202.
2. El servicio de consentimiento guarda la revocación, su auditoría y el evento en una sola transacción.
3. El relevo publica `ConsentimientoRevocado` en `fm.consentimientos` y espera la confirmación de RabbitMQ.
4. El servicio de cuentas lo recibe en `cuentas.consentimiento-revocado`, desvincula las cuentas del banco B y borra sus movimientos y su saldo en Redis.
5. Publica `DatosEliminados` con cuántas cuentas y movimientos borró.
6. El servicio de consentimiento lo registra en la auditoría del titular como `ELIMINACION` del actor `servicio-cuentas`.

## Ejecución

Requisitos: Docker Desktop en ejecución.

```
docker compose up -d --build
docker compose ps
```

El servicio de cuentas queda en http://localhost:8081 y el de consentimiento en http://localhost:8082.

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

Las credenciales son solo de desarrollo local. Para cambiarlas se copia `.env.example` como `.env`.
