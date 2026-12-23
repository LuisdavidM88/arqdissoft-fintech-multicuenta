# Arquitectura de la Plataforma Fintech Multicuenta

Este documento explica qué problema resuelve la plataforma, hasta dónde llega y por qué se construyó así. Los diagramas están en IcePanel: [Contexto](https://s.icepanel.io/NB1pZ0su9uGM7r/A8Um), [Contenedores](https://s.icepanel.io/NB1pZ0su9uGM7r/HnJk) y los componentes de los servicios de [cuentas](https://s.icepanel.io/NB1pZ0su9uGM7r/DWme), [consentimiento](https://s.icepanel.io/NB1pZ0su9uGM7r/G8Nz), [alertas](https://s.icepanel.io/NB1pZ0su9uGM7r/3Tvl) y [recomendaciones](https://s.icepanel.io/NB1pZ0su9uGM7r/O9Kg). La API está en [SwaggerHub](https://app.swaggerhub.com/apis-docs/udla-3d2/fintech-multicuenta/1.0.0).

## 1. Problema

Una persona con cuentas en varios bancos tiene que entrar a una aplicación distinta para ver cada una. No sabe cuánto dinero tiene en total, no nota que paga dos veces la misma suscripción desde bancos diferentes y puede tardar días en darse cuenta de un movimiento que no hizo.

La plataforma reúne esas cuentas en una sola interfaz, web y móvil. La dificultad está en que cada banco entrega sus datos con un formato y una autenticación diferentes, cualquiera de ellos puede fallar y todo lo que se maneja son datos personales protegidos por la LOPDP.

## 2. Alcance

| Incluye | No incluye |
|---|---|
| Ver saldos y movimientos de los bancos A, B y C, que responden en JSON, XML y CSV | Transferencias o pagos: la plataforma solo consulta |
| Tablero personal con gastos por categoría y recomendaciones de ahorro | Asesoría de inversiones o créditos |
| Alertas de movimientos inusuales, con reglas del usuario, por push y correo | Bloquear tarjetas o cuentas: eso se hace con el banco |
| Permisos por banco y por finalidad, y los derechos del titular según la LOPDP | Conexión con bancos reales: los tres están simulados con datos ficticios |
| Vista de soporte para atender las solicitudes de los titulares | Publicación en las tiendas de aplicaciones |

**Quiénes la usan.** El usuario, que es el titular de los datos, entra por la web o el móvil. El analista de soporte atiende solicitudes y revisa la auditoría, pero no puede ver las cuentas.

## 3. Estilos de arquitectura

La plataforma combina cuatro estilos. Cada uno responde a una parte del problema.

| Estilo | Para qué se usa | Ventajas | Riesgos | Cómo se controla el riesgo |
|---|---|---|---|---|
| **Cliente-servidor** | La web y el móvil muestran la información; las reglas y los datos están en el servidor | Dos aplicaciones con una misma API; ningún dato bancario queda guardado en el cliente | La entrada es un punto único de falla | El gateway no guarda estado, así que se pueden agregar réplicas |
| **Microservicios** | Cuentas, consentimiento, alertas y recomendaciones son servicios separados, cada uno con su base de datos | Cada función escala y se despliega por separado; si cae una, las demás siguen | Más piezas que operar y datos repartidos entre servicios | Contenedores iguales para todos, integración continua, monitoreo con alertas, Circuit Breaker por servicio y copias locales de los permisos |
| **Orientada a eventos** | Los movimientos nuevos, las alertas y los cambios de permisos viajan por RabbitMQ | Los servicios no se esperan entre sí; se agrega un consumidor sin tocar a quien publica | Los datos tardan un momento en coincidir, y un mensaje puede perderse o llegar dos veces | Bandeja de salida con confirmación, consumidores idempotentes y colas de mensajes fallidos |
| **Sin servidor (funciones)** | Detectar movimientos inusuales y notificar | Código pequeño y sin estado, que solo trabaja cuando llega un mensaje; crece según la cola | Arranque en frío y dependencia de un proveedor | Spring Cloud Function separa la lógica del proveedor: hoy corre en un contenedor y puede pasar a una nube |

**Alternativas descartadas**

- **Monolito.** Es más simple de operar, pero no permite escalar las alertas y las recomendaciones por separado, que es una condición del caso. Además, un error en ellas afectaría a la consulta de saldos.
- **SOA con un bus central (ESB).** Pondría las reglas de integración en una sola pieza compartida por todos. Aquí RabbitMQ solo transporta mensajes y cada servicio mantiene sus reglas.

## 4. De cada condición del caso a su decisión

| Condición | Decisión | Dónde se ve |
|---|---|---|
| APIs bancarias con datos y formatos distintos | Un adaptador por banco que traduce a un modelo común | `AdaptadorBancoA`, `AdaptadorBancoB` y `AdaptadorBancoC` en `ms-cuentas` |
| Una única interfaz centralizada | Un API Gateway como única entrada y un contrato OpenAPI para las dos aplicaciones | `api-gateway` y [`docs/api`](api/fintech-multicuenta-openapi.yaml) |
| Tablero personalizado con recomendaciones automáticas de ahorro | Un servicio que recalcula cada vez que llegan movimientos, con una estrategia por tipo de consejo | `ms-recomendaciones` |
| Alertas de movimientos inusuales | Una función evalúa cada movimiento, un servicio aplica las reglas del usuario y otra función avisa | `fn-detector`, `ms-alertas` y `fn-notificador` |
| Escalar de forma independiente | Alertas y recomendaciones tienen su propio servicio, base y colas, y su trabajo se reparte entre réplicas | Colas en [`infra/rabbitmq`](../infra/rabbitmq) y `FOR UPDATE SKIP LOCKED` en las tareas programadas |
| Alta disponibilidad | Si falla un banco se muestra el último saldo guardado, marcado como no reciente; si falla un servicio, los demás responden; si falla RabbitMQ, los eventos esperan | `AdaptadorBancoResiliente`, `ServicioSaldos`, `BandejaSalida` y `herramientas/probar-caidas.ps1` |
| Saber a tiempo que algo falló | Métricas de cada servicio, un tablero y alertas por correo que dicen qué falla y qué hacer | [`infra/monitoreo`](../infra/monitoreo) y `herramientas/probar-monitoreo.ps1` |
| Web y móvil | Dos aplicaciones que consumen la misma API, con tipos generados del contrato | [`aplicaciones/web`](../aplicaciones/web) y [`aplicaciones/movil`](../aplicaciones/movil) |
| Datos sensibles según la LOPDP | Permiso por banco y finalidad, cifrado con claves fuera de la aplicación y registro de accesos | `ms-consentimiento`, Vault y Keycloak |

## 5. Patrones aplicados

| Patrón | Dónde está | Qué resuelve |
|---|---|---|
| Adapter | Los tres adaptadores de `ms-cuentas` | Traduce JSON, XML y CSV a `SaldoBancario` y `MovimientoBancario` |
| Strategy | `SelectorAdaptadorBanco` y las tres clases de `EstrategiaRecomendacion` | Elige el banco o el tipo de consejo sin llenar el código de condiciones |
| Decorator | `AdaptadorBancoResiliente` | Agrega el circuito y el reintento sin cambiar los adaptadores |
| API Gateway | `api-gateway` | Una sola entrada que valida el token, limita y enruta |
| Circuit Breaker | Uno por banco en `ms-cuentas` y uno por servicio en `api-gateway` | Deja de esperar a quien no responde |
| Token Bucket | `LimitePeticionesFiltro` en `api-gateway`, con el conteo en Redis | Evita que un usuario sature la plataforma o a los bancos |
| Cache-Aside | `CacheSaldos` (5 minutos) y `CacheGastos` (10 minutos), en Redis | Responde más rápido y llama menos a los bancos |
| Publish/Subscribe | Exchanges `fm.movimientos`, `fm.alertas` y `fm.consentimientos` | Un evento llega a varios servicios sin que se conozcan |
| Transactional Outbox | `BandejaSalida` y `RelevoEventosSalientes` en cuentas, consentimiento y alertas | El dato y su evento se guardan juntos: ninguno se pierde |
| Idempotent Consumer | Los consumidores de cuentas, consentimiento, alertas y recomendaciones | Un mensaje repetido no cambia nada |
| Dead Letter Queue | Una cola `.dlq` por cada cola de trabajo | Aparta el mensaje que falla para que no bloquee a los demás |
| Database per Service | Una base y un usuario de PostgreSQL por servicio | Un servicio no puede leer los datos de otro |

## 6. Protección de datos (LOPDP)

| Principio o derecho | Cómo se cumple |
|---|---|
| Consentimiento | Se da por banco y por finalidad, dura 12 meses como máximo y se retira cuando el titular quiera |
| Finalidad | Cada servicio usa solo los movimientos de los bancos autorizados para su finalidad |
| Minimización | Los eventos no llevan el número de cuenta y el token no lleva nombre ni correo |
| Conservación | Recomendaciones borra los movimientos a los 90 días; al retirar un permiso se borran los datos que dependían de él |
| Seguridad | Números de cuenta cifrados con AES-256-GCM en Vault y enmascarados en pantalla; acceso con OAuth2 y PKCE; redes separadas |
| Acceso, portabilidad, rectificación y eliminación | Rutas `/v1/titular`, disponibles en la web y en el móvil |
| Responsabilidad demostrable | Auditoría que solo permite agregar registros; el titular puede ver quién consultó sus datos |

## 7. Límites del entorno actual

- Todo corre en un solo equipo con Docker Compose. RabbitMQ, PostgreSQL y Redis tienen un solo nodo, así que se recuperan de un reinicio pero no de la pérdida del equipo.
- Los bancos y el servicio de push son simulaciones, y los correos llegan a una bandeja de prueba.
- Las llamadas internas y las de los bancos simulados van por HTTP. Fuera de este entorno, la entrada y los bancos usan HTTPS, como se indica en los diagramas.
