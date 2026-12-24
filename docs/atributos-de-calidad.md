# Análisis de atributos de calidad

La consigna pide analizar caché, balanceo, indexación, redundancia, disponibilidad, concurrencia, latencia, costo y proyección, y rendimiento y escalabilidad. Para cada uno se explica qué se decidió, qué se comprobó y hasta dónde llega. Las cifras de carga salen de las [pruebas con k6](pruebas-de-carga.md) y se pueden repetir con los scripts de `herramientas`.

## Resumen

| Atributo | Decisión | Evidencia | Límite actual |
|---|---|---|---|
| Caché | Redis guarda los saldos 5 minutos y los gastos del mes 10 minutos | Los saldos bajan de 43,7 ms a 5,7 ms | Un saldo puede tener hasta 5 minutos de antigüedad |
| Balanceo | HAProxy reparte por turnos y revisa cada réplica cada 2 segundos | 40 consultas repartidas 20 y 20 | El balanceador es uno solo |
| Indexación | Índices por titular y fecha en cada base | Con 1.000.000 de movimientos, de 35,7 ms a 0,3 ms | Cada índice ocupa espacio y se actualiza en cada inserción |
| Redundancia | Dos réplicas del gateway, de alertas y de recomendaciones | Una sola basta para atender | Los datos y el balanceador tienen un nodo |
| Disponibilidad | Circuit Breaker, último saldo guardado, eventos en espera y reintento en otra réplica | 0 fallas de 16.565 peticiones con dos réplicas apagadas | Todo está en un mismo equipo |
| Concurrencia | Límite por usuario, cupo por servicio y reparto de filas con `SKIP LOCKED` | 80 usuarios a la vez sin rechazos ni alertas repetidas | El cupo es de 200 peticiones por servicio |
| Latencia | Meta: El 95 % de las consultas en menos de 1 segundo | 91 ms con dos réplicas y 661 ms con una | Medido en un computador, no en un servidor |
| Costo y proyección | Software libre y solo tres piezas replicadas; la nube, por etapas | 0 USD hoy; de 0,13 a 0,01 USD por usuario al crecer | Estimación con precios de lista y supuestos de uso |
| Rendimiento y escalabilidad | Cada servicio crece sin tocar a los demás | 386 peticiones por segundo con dos réplicas; recomendaciones pasó de dos a tres sin reiniciar nada | PostgreSQL crece en vertical |

## Caché

Se usa Cache-Aside: el servicio busca primero en Redis y, si no está, pregunta al banco o a la base y guarda la respuesta. El saldo dura 5 minutos porque pedirlo cada vez a tres bancos es lento y los sobrecarga, mientras que un saldo de hace unos minutos sigue siendo útil para una aplicación que solo consulta. Los gastos duran 10 minutos y además se borran cuando se recalculan, así que no se muestra un valor viejo después de sincronizar.

| Consulta | Sin caché | Con Redis |
|---|---:|---:|
| Saldos de los tres bancos | 43,7 ms | 5,7 ms |
| Gastos por categoría | 5,4 ms | 3,5 ms |

En la prueba de carga se abrieron 3.476 libretas sin llamar a los bancos; sin caché habrían sido 10.428 llamadas. En los gastos la mejora es pequeña porque la consulta ya usa un índice. Redis tiene un máximo de 128 MB y, si se llena, descarta primero lo que menos se usa entre las claves con vencimiento (`volatile-lru`). Si Redis no responde en 500 ms, el servicio sigue sin caché.

## Balanceo

HAProxy recibe todas las peticiones y las reparte por turnos (*round robin*) entre las réplicas del API Gateway. El gateway llega a alertas y a recomendaciones por el mismo balanceador, dentro de la red interna. Se eligió el reparto por turnos porque las réplicas son iguales y las consultas duran poco, así que no hace falta medir cuál está más ocupada.

En la prueba, 40 consultas se repartieron 20 y 20 en cada grupo. Cada 2 segundos se revisa la salud de cada réplica: la que falla dos veces seguidas sale del reparto y vuelve cuando se recupera. Las réplicas se descubren en el DNS de Docker, por lo que agregar una no cambia la configuración.

## Indexación

Casi todas las consultas buscan los datos de una persona en un rango de fechas. Por eso los índices empiezan por el titular o la cuenta y siguen con la fecha: `(titular_id, fecha)` en recomendaciones, `(cuenta_id, fecha DESC)` en cuentas y `(titular_id, creada_en DESC)` en alertas. También hay índices parciales, que solo incluyen las filas que se buscan, como los eventos sin publicar o los permisos vigentes, e índices únicos que impiden guardar dos veces el mismo movimiento o el mismo evento.

| Gastos del mes de un titular | Mediana | Páginas leídas |
|---|---:|---:|
| Sin índice por titular | 35,7 ms | 18.874 |
| Con `(titular_id, fecha)` | 0,3 ms | 75 |

La medición se hizo en el PostgreSQL 17 de la plataforma, con 1.000.000 de movimientos ficticios de 5.000 titulares y la misma consulta del servicio. Se repite con `herramientas/medir-indices.sql`. El índice ocupa 39 MB para una tabla de 147 MB, y se acepta porque los movimientos se leen muchas más veces de las que se insertan.

## Redundancia

Se replicó lo que más se consulta: el gateway, por donde pasa todo, y los dos servicios que el caso pide escalar. Las réplicas no guardan sesión, el límite de peticiones y la caché están en Redis, y los consumidores de RabbitMQ descartan los eventos repetidos, así que cualquiera puede atender a cualquier usuario.

Cuentas y consentimiento tienen una réplica porque la caché y las copias locales de los permisos les quitan casi toda la carga. PostgreSQL, Redis, RabbitMQ y Vault también tienen un solo nodo: conservan sus datos en volúmenes y se recuperan de un reinicio, pero no de la pérdida del equipo. Las colas ya son de tipo *quorum*, que es el que se replica cuando RabbitMQ tiene tres nodos.

## Disponibilidad

Cada falla tiene una respuesta prevista, y todas se probaron apagando contenedores:

| Falla | Qué ve el usuario |
|---|---|
| Un banco no responde | Su último saldo guardado, con la hora, y los otros bancos con normalidad |
| Se cae recomendaciones | Cuentas y alertas siguen; el tablero avisa que esa parte no está disponible |
| Se cae RabbitMQ | Puede sincronizar; los eventos esperan en la bandeja de salida y se publican al volver |
| Se cae Vault | Ve sus saldos, pero no puede vincular cuentas: nunca se guarda un número sin cifrar |
| Se cae Redis | Todo funciona, más lento |
| Se apagan un gateway y una réplica de recomendaciones | Nada: 0 peticiones fallidas de 16.565, aunque más lentas |

Si cada réplica estuviera disponible el 99 % del tiempo y fallaran por separado, dos dejarían ese servicio en 99,99 %. Es un cálculo y no una medición: hoy las dos están en el mismo equipo, así que no se protegen de que el equipo se apague.

## Concurrencia

- **Entre usuarios.** Cada uno puede hacer 10 peticiones por segundo con ráfagas de 40 (Token Bucket). El conteo está en Redis, por eso es uno solo aunque haya dos gateways: en la prueba, la petición 41 seguida recibió un 429.
- **Entre servicios.** Cada servicio tiene un cupo de 200 peticiones a la vez (Bulkhead). Si uno se pone lento, solo se llena su cupo.
- **Entre réplicas.** Las tareas programadas toman filas distintas con `FOR UPDATE SKIP LOCKED`, y cada evento tiene un identificador único en la base. Con dos consumidores por cola no se repitió ninguna alerta.
- **En los datos.** La cuenta tiene un número de versión (bloqueo optimista) y las operaciones que crean algo aceptan una llave de idempotencia, para que un reintento del móvil no lo duplique.

Con 80 usuarios a la vez no hubo rechazos. Antes sí los había, porque el Circuit Breaker del gateway traía un límite de 25 llamadas simultáneas por servicio; se subió a 200 y quedó una prueba automática.

## Latencia

La meta es que el 95 % de las consultas termine en menos de 1 segundo, y es la misma que vigila la alerta `EntradaLenta`. Se usa el percentil 95 porque el promedio esconde las respuestas lentas.

| Prueba con 80 usuarios | Mediana | Percentil 95 | Percentil 99 |
|---|---:|---:|---:|
| Una réplica | 60 ms | 661 ms | 1.093 ms |
| Dos réplicas | 6 ms | 91 ms | 460 ms |
| Dos réplicas y se apagan dos | 25 ms | 303 ms | 525 ms |

Lo que más la reduce es no esperar: los saldos salen de la caché, la sincronización responde 202 y sigue por colas, y las llamadas a los bancos se cortan a los 3 segundos.

## Costo y proyección

Hoy la plataforma cuesta 0 USD: usa software libre, GitHub Actions en un repositorio público y Docker Hub gratuito, y sus 25 contenedores caben en 5,3 GB de memoria. Para estimar la nube se usaron los precios de Azure en la región East US, con un mes de 730 horas y sin restar la parte gratuita ([Azure Retail Prices](https://prices.azure.com/api/retail/prices), consultado el 23 de diciembre de 2026).

| Opción | Cálculo | USD al mes |
|---|---|---:|
| Un servidor con el mismo Docker Compose | B4ms, 4 vCPU y 16 GiB: 730 h × 0,166 | 121,18 |
| Una réplica en Azure Container Apps | 0,5 vCPU y 1 GiB, inactiva todo el mes o activa todo el mes | 11,83 a 39,42 |
| PostgreSQL administrado | B1ms: 730 h × 0,017, más 32 GB × 0,115 | 16,09 |
| Redis administrado | B0: 730 h × 0,016 | 11,68 |

Las tres réplicas adicionales costarían entre 35,48 y 118,26 USD al mes. Replicar también cuentas y consentimiento sumaría entre 23,65 y 78,84 USD sin una mejora que las pruebas muestren, y por eso no se replicaron. Para empezar conviene el servidor único, que es más barato y ya está probado. Los servicios administrados se justifican cuando haga falta una segunda zona, y en ese caso PostgreSQL debe pasar a un nivel superior, porque el B1ms no admite redundancia entre zonas ([Microsoft](https://learn.microsoft.com/azure/reliability/reliability-postgresql-flexible-server)).

**Proyección.** El costo se calculó para tres tamaños. Se supone que cada usuario abre la aplicación tres veces al día, que cada apertura hace cinco consultas (como en la prueba de carga), que la quinta parte del día se concentra en una hora y que cada persona tiene 60 movimientos al mes entre sus bancos. El espacio se midió llenando las tablas reales: un millón de movimientos ocupa 325 MB en cuentas y 292 MB en recomendaciones, contando los índices.

| | 1.000 usuarios | 10.000 usuarios | 100.000 usuarios |
|---|---:|---:|---:|
| Peticiones por segundo en la hora pico | 0,8 | 8,3 | 83,3 |
| Movimientos nuevos al mes | 60.000 | 600.000 | 6.000.000 |
| Datos al cabo de un año | 0,3 GB | 2,8 GB | 28 GB |
| Aplicaciones | Un servidor B4ms con disco de 128 GB | 13 unidades en Container Apps | 22 unidades en Container Apps |
| PostgreSQL | En el mismo servidor | 2 vCPU, con copia en otra zona | 4 vCPU, con copia en otra zona |
| Redis | En el mismo servidor | B0, dos nodos | B1, dos nodos |
| **USD al mes** | **130,78** | **446 a 805** | **859 a 1.466** |
| USD por usuario al mes | 0,13 | 0,04 a 0,08 | 0,01 |

Una unidad son 0,5 vCPU y 1 GiB. Las 13 son dos réplicas de gateway, alertas y recomendaciones, una de cuentas y otra de consentimiento, la web, RabbitMQ, Vault y Keycloak, que usa dos. Las 22 agregan la tercera réplica de las tres primeras, la segunda de cuentas, consentimiento y Keycloak, y dos nodos más de RabbitMQ. Precios de lista por hora: PostgreSQL Ddsv5 de 2 y 4 vCPU, 0,178 y 0,356; Redis B0 y B1, 0,016 y 0,032; disco E10, 9,60 al mes; peticiones de Container Apps, 0,40 por millón. La copia de PostgreSQL se cobra igual que la base principal.

- **Lo que crece primero son los datos y no las peticiones.** Con 100.000 usuarios la hora pico tendría unas 83 peticiones por segundo, y dos réplicas atendieron 386 en la prueba. En cambio se guardarían 28 GB por año, así que el siguiente gasto importante es PostgreSQL.
- **Pasar del servidor único a la nube administrada se justifica por disponibilidad.** Un servidor aguanta más de 1.000 usuarios, pero si se apaga se detiene todo.
- **Las funciones casi no pesan.** En AWS Lambda un millón de movimientos costaría unos 0,27 USD: 0,20 por las invocaciones y el resto por 4 ms con 1 GB de memoria ([tarifa de AWS Lambda](https://aws.amazon.com/lambda/pricing/)). Con 100.000 usuarios serían 1,60 USD al mes.

## Rendimiento y escalabilidad

Con dos réplicas la plataforma atendió 386 peticiones por segundo y con una 334, un 16 % más. No es el doble porque los 80 usuarios de la prueba esperan un segundo entre consulta y consulta, así que lo máximo que podían pedir eran unas 400 por segundo. Donde sí se nota la segunda réplica es en las respuestas más lentas, que bajan de 661 a 91 ms.


Alertas y recomendaciones tienen su propio servicio, base y colas. Con un comando, recomendaciones pasó de dos a tres réplicas mientras alertas y el gateway seguían con dos; el balanceador encontró la nueva sin reiniciarse y las tres atendieron 10 consultas cada una. Las funciones crecen según la cola, porque cada mensaje lo toma un solo consumidor. La alerta `ColaAcumulada` avisa cuando hay más de 100 mensajes en espera, que es la señal para agregar réplicas.

El siguiente límite es PostgreSQL, que crece en vertical. Como cada servicio tiene su base, se puede mover la más cargada a otro servidor sin tocar a las demás. Las recomendaciones además borran los movimientos a los 90 días, así que su tabla no crece sin fin.
