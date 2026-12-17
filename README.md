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
| [`bancos-simulados`](bancos-simulados) | Los tres bancos externos simulados con WireMock |
| [`herramientas`](herramientas) | Scripts para verificar la infraestructura y simular la caída de un banco |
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
