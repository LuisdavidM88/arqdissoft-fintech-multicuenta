# Pruebas de carga

El caso pide que cada funcionalidad escale de forma independiente y que la plataforma siga disponible cuando algo falla. Estas pruebas miden las dos condiciones con k6: cuánto mejora la respuesta al pasar de una réplica a dos, qué le ocurre al usuario si dos réplicas se apagan en plena carga y cuánto ayuda la caché.

Las pruebas se repiten con `herramientas/probar-carga.ps1`. El recorrido de cada usuario está en `herramientas/carga/libreta.js`.

## 1. Qué se midió y cómo

| Aspecto | Valor |
|---|---|
| Usuarios a la vez | 80 titulares distintos, cada uno con su token y sus cuentas en los bancos A, B y C |
| Qué hace cada uno | Abre la libreta como la web y el móvil: cinco consultas en paralelo (cuentas, movimientos, alertas, recomendaciones y gastos), y vuelve a mirarla un segundo después |
| Duración | 45 segundos medidos en cada prueba, después de una carga de calentamiento que no se cuenta |
| Entrada | El balanceador, igual que un usuario: inicio de sesión con Keycloak, permisos y límites de peticiones activos |
| Réplicas | Gateway, alertas y recomendaciones: dos de cada uno, o una |
| Límite de procesador | Medio núcleo por réplica mientras se mide |
| Metas | El 95 % de las consultas en menos de 1 segundo y menos del 1 % con error. Son las mismas que vigila Prometheus |
| Equipo | Un solo computador con Docker Desktop y 7,57 GB de memoria para los contenedores |

**Por qué se limita el procesador.** Un solo computador genera la carga y también la atiende. Sin límite, una réplica nunca llega a su máximo y no se ve qué aporta la segunda. Con medio núcleo se acerca a él con 80 usuarios.

**Por qué se calienta antes.** Java compila mientras corre el código que más usa, así que un servicio recién iniciado responde más lento. Las pruebas se hacen en el orden dos réplicas, caída y una réplica, para que todas las réplicas medidas ya estén en su velocidad normal.

## 2. Resultados

Corrida del 23 de diciembre de 2026: 8 de 8 verificaciones correctas.

| Prueba | Peticiones | Por segundo | Mediana | Percentil 95 | Percentil 99 | Fallidas |
|---|---:|---:|---:|---:|---:|---:|
| Dos réplicas | 17.380 | 386,2 | 6 ms | 91 ms | 460 ms | 0 |
| Dos réplicas y dos se apagan a mitad de la prueba | 16.565 | 368,1 | 25 ms | 303 ms | 525 ms | 0 |
| Una réplica | 15.045 | 334,3 | 60 ms | 661 ms | 1.093 ms | 0 |

El percentil 95 es el tiempo que no superan 95 de cada 100 consultas. Describe mejor lo que siente el usuario que el promedio, porque no esconde las respuestas lentas.

**Caché.** Se mide al terminar cada carga, con un solo usuario, para comparar Redis con el origen de los datos sin que influya la espera por procesador. Estos valores son los de la prueba con dos réplicas:

| Consulta | Sin caché | Con Redis |
|---|---:|---:|
| Saldos de los tres bancos | 43,7 ms, preguntando a cada banco | 5,7 ms |
| Gastos por categoría | 5,4 ms, calculados en PostgreSQL | 3,5 ms |

En esa prueba se abrieron 3.476 libretas sin una sola llamada a los bancos. Sin caché habrían sido 10.428.

## 3. Qué significan

- **Escalabilidad.** Con la segunda réplica el percentil 95 baja de 661 a 91 ms, unas siete veces menos. Las peticiones por segundo suben solo un 16 % porque los 80 usuarios esperan un segundo entre libreta y libreta: el máximo que pueden pedir está cerca de 400 por segundo.
- **Disponibilidad.** Al apagar de golpe un gateway y una réplica de recomendaciones ninguna petición falló. Las que estaban en curso se repitieron en la réplica sana; el costo fue responder más lento, con un percentil 95 de 303 ms.
- **Latencia.** Las tres pruebas cumplen la meta de 1 segundo en el percentil 95. Con una réplica el percentil 99 ya la pasa (1.093 ms), que es la señal de que hace falta la segunda.
- **Caché.** Importa sobre todo con los bancos: los saldos llegan casi ocho veces más rápido y los bancos dejan de recibir tres llamadas por cada libreta abierta. En los gastos la diferencia es pequeña porque la consulta ya usa índices.
- **Costo.** Se replica solo lo que recibe más consultas. Cuentas y consentimiento siguen con una réplica porque la caché y las copias locales de los permisos les quitan casi toda la carga.

## 4. Problemas que encontraron las pruebas

| Qué se vio | Causa | Corrección | Resultado |
|---|---|---|---|
| El gateway rechazaba consultas con pocos usuarios, sin que ningún servicio estuviera caído | El límite de llamadas simultáneas que trae la biblioteca del Circuit Breaker es de 25 por servicio | Límite propio de 200 (`gateway.circuito.concurrencia-maxima`) y una prueba automática que falla con el valor anterior | Ningún rechazo con 80 usuarios |
| Al apagar una réplica fallaba el 7 % de las peticiones | El balanceador cerraba también las conexiones que estaba pasando a la réplica sana | Se quitó esa opción (`on-marked-down shutdown-sessions`) de `haproxy.cfg` | 0 fallidas de 16.565 |
| Una réplica recién encendida recibía consultas antes de estar lista | El balanceador la daba por sana hasta la primera revisión | Las réplicas nuevas empiezan fuera de servicio (`init-state down`) y entran cuando responden su revisión de salud | Entran solas, 17 s después de encenderlas |

## 5. Límites de la medición

- Todo corre en un solo computador, así que los números sirven para comparar las pruebas entre sí y no para estimar la capacidad de un servidor real.
- Los bancos son simuladores y responden casi de inmediato. Con bancos reales la consulta sin caché sería más lenta y la caché ayudaría más.
- El balanceador, PostgreSQL, Redis y RabbitMQ tienen una sola instancia. Para producción se propone usar servicios administrados con respaldo en otra zona.
