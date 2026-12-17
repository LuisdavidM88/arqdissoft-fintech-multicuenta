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
| [`services/ms-cuentas`](services/ms-cuentas) | Servicio de cuentas: adaptadores de los tres bancos, modelo común y persistencia |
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

Spring Boot 3.5 con Java 21. Integra los tres bancos y traduce sus respuestas a un modelo común (`SaldoBancario`, `MovimientoBancario`), de modo que el resto de la plataforma no depende del formato de cada banco.

- **Adapter y Strategy.** Cada banco tiene su adaptador (`AdaptadorBancoA`, `AdaptadorBancoB`, `AdaptadorBancoC`) que implementa la interfaz `AdaptadorBanco`. El `SelectorAdaptadorBanco` entrega el que corresponde a la cuenta. Agregar un banco es crear un adaptador más.
- **Errores homogéneos.** Los errores técnicos de los tres bancos se traducen a las mismas excepciones del dominio: banco no disponible (tiempo agotado o 5xx), credenciales rechazadas, cuenta inexistente o respuesta inválida.
- **Idempotencia.** Un movimiento se identifica por la pareja cuenta e identificador del banco, que es única en la base. Para el banco C, que no entrega identificadores, se calcula uno estable con un hash de la fila. Sincronizar varias veces nunca duplica movimientos.
- **LOPDP.** El número de cuenta se guarda cifrado con AES-256-GCM, se busca por una huella HMAC-SHA256 y solo se muestra enmascarado (`****6789`). El lector XML del banco B bloquea DOCTYPE y entidades externas (XXE).
- **Persistencia.** PostgreSQL (`fm_cuentas`) con esquema versionado en Flyway: tablas `cuenta_vinculada` y `movimiento`.

**Pruebas:** 40 pruebas automáticas. Los adaptadores se prueban contra los mismos mappings de `bancos-simulados` que usa docker-compose, y los repositorios y la prueba de punta a punta usan PostgreSQL 17 real con Testcontainers. No hace falta instalar Java ni Maven; se ejecutan dentro de Docker:

```
.\herramientas\probar-servicio.ps1 -Servicio ms-cuentas
```

## Ejecución

Requisitos: Docker Desktop en ejecución.

```
docker compose up -d
docker compose ps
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

Las credenciales son solo de desarrollo local. Para cambiarlas se copia `.env.example` como `.env`.
