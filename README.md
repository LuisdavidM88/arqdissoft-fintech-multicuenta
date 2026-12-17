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
| `fm.consentimientos` | `consentimiento.revocado` | `cuentas.consentimiento-revocado` |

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
- **Persistencia.** PostgreSQL (`fm_cuentas`) con esquema versionado en Flyway: `cuenta_vinculada`, `movimiento` y `sincronizacion`.

| Endpoint | Uso |
|---|---|
| `GET /v1/cuentas` | Cuentas del titular con saldo, fuente del saldo y saldo consolidado |
| `POST /v1/cuentas` | Vincula una cuenta (confirma con el banco que existe) |
| `GET /v1/cuentas/{id}`, `DELETE /v1/cuentas/{id}` | Consulta o desvincula una cuenta |
| `GET /v1/cuentas/{id}/movimientos`, `GET /v1/movimientos` | Movimientos paginados, con filtros de fecha, banco y tipo |
| `POST /v1/sincronizaciones`, `GET /v1/sincronizaciones/{id}` | Sincroniza y devuelve el estado por banco (`COMPLETADA`, `PARCIAL`, `FALLIDA`) |
| `GET /actuator/health`, `/actuator/circuitbreakers`, `/actuator/circuitbreakerevents`, `/actuator/prometheus` | Salud, estado de los circuitos y métricas |

El titular se identifica con la cabecera `X-Titular-Id`, que en el despliegue completo pone el API Gateway después de validar el token. El servicio no se expone directamente a Internet.

Limitación conocida: si RabbitMQ no está disponible justo al confirmar una sincronización, el evento se registra como error y se pierde. La mejora prevista es una tabla *outbox*.

**Pruebas:** 61 pruebas automáticas. Los adaptadores se prueban contra los mismos mappings de `bancos-simulados` que usa docker-compose, y las pruebas de integración usan PostgreSQL 17, Redis 7.4 y RabbitMQ 4.1 reales con Testcontainers. Se ejecutan dentro de Docker, sin instalar Java ni Maven:

```
.\herramientas\probar-servicio.ps1 -Servicio ms-cuentas
```

## Ejecución

Requisitos: Docker Desktop en ejecución.

```
docker compose up -d --build
docker compose ps
```

El servicio de cuentas queda en http://localhost:8081.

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
