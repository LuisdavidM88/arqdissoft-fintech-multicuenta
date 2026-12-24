// Prueba de carga con k6: muchos titulares abren su libreta a la vez, como lo hacen la web y el móvil (cinco consultas en
// paralelo), y vuelven a mirarla un segundo después. Todo entra por el API Gateway con el token de cada titular.
// La ejecuta herramientas/probar-carga.ps1. Variables: ENTRADA, USUARIOS, SEGUNDOS, CALENTAMIENTO, NOMBRE, CLAVE.
import http from 'k6/http';
import { check, sleep } from 'k6';
import { Counter, Trend } from 'k6/metrics';

const ENTRADA = __ENV.ENTRADA || 'http://localhost:8080';
const USUARIOS = Number(__ENV.USUARIOS || 40);
const SEGUNDOS = Number(__ENV.SEGUNDOS || 45);
const CALENTAMIENTO = Number(__ENV.CALENTAMIENTO || 15);   // Java responde más lento al arrancar: esos segundos no se miden
const NOMBRE = __ENV.NOMBRE || 'prueba';
const CLAVE = __ENV.CLAVE || 'Flujo.Dev2026';

const LIBRETA = {
  cuentas: '/v1/cuentas',
  movimientos: '/v1/movimientos?pagina=1&tamanoPagina=8',
  alertas: '/v1/alertas',
  recomendaciones: '/v1/tablero/recomendaciones',
  gastos: '/v1/tablero/gastos?mes=',
};
/** El mes actual y los tres anteriores. */
const MESES = Array.from({ length: 4 }, (_, n) => { const d = new Date(); return new Date(Date.UTC(d.getUTCFullYear(), d.getUTCMonth() - n, 15)).toISOString().slice(0, 7); });
const RUTAS = Object.keys(LIBRETA);

const tiempos = {
  saldosDeLosBancos: new Trend('saldos_de_los_bancos', true), saldosDeRedis: new Trend('saldos_de_redis', true),
  gastosDePostgresql: new Trend('gastos_de_postgresql', true), gastosDeRedis: new Trend('gastos_de_redis', true),
};
const limitadas = new Counter('peticiones_limitadas');
const libretas = new Counter('libretas_abiertas');

export const options = {
  setupTimeout: '4m',
  scenarios: {
    calentamiento: { executor: 'constant-vus', vus: USUARIOS, duration: `${CALENTAMIENTO}s`, gracefulStop: '2s', env: { FASE: 'calentamiento' } },
    carga: { executor: 'constant-vus', vus: USUARIOS, startTime: `${CALENTAMIENTO + 2}s`, duration: `${SEGUNDOS}s`, gracefulStop: '10s', env: { FASE: 'carga' } },
    // Al final, ya sin carga, un solo titular a la vez: así se compara Redis con PostgreSQL sin que influya la espera por CPU
    cache: { executor: 'per-vu-iterations', vus: 1, iterations: 1, startTime: `${CALENTAMIENTO + SEGUNDOS + 14}s`, exec: 'medirCache' },
  },
  // Metas de la plataforma: consultas en menos de 1 s y casi ninguna con error. La alerta EntradaLenta usa el mismo límite
  thresholds: {
    'http_req_duration{fase:carga}': ['p(95)<1000'],
    'http_req_failed{fase:carga}': ['rate<0.01'],
    ...Object.fromEntries(RUTAS.map((r) => [`http_req_duration{fase:carga,ruta:${r}}`, ['p(95)<1000']])),
  },
  summaryTrendStats: ['avg', 'med', 'p(95)', 'p(99)', 'max', 'count'],
};

const uuid = () => 'xxxxxxxx-xxxx-4xxx-8xxx-xxxxxxxxxxxx'.replace(/x/g, () => Math.floor(Math.random() * 16).toString(16));
const correo = (n) => `carga.${String(n).padStart(3, '0')}@correo.ec`;
const cabeceras = (token, mas = {}) => ({ headers: { Authorization: `Bearer ${token}`, 'Content-Type': 'application/json', ...mas } });
const enGrupos = (lista, tamano) => Array.from({ length: Math.ceil(lista.length / tamano) }, (_, i) => lista.slice(i * tamano, (i + 1) * tamano));

function iniciarSesiones() {
  const tokens = [];
  for (const grupo of enGrupos(Array.from({ length: USUARIOS }, (_, i) => i + 1), 5)) {
    const respuestas = http.batch(grupo.map((n) => ['POST', `${ENTRADA}/auth/realms/fintech/protocol/openid-connect/token`,
      { grant_type: 'password', client_id: 'pruebas-locales', scope: 'openid', username: correo(n), password: CLAVE }]));
    respuestas.forEach((r, i) => {
      if (r.status !== 200) throw new Error(`Inicio de sesión de ${correo(grupo[i])}: HTTP ${r.status} ${r.body}`);
      tokens.push(r.json('access_token'));
    });
    sleep(0.5);   // el límite del inicio de sesión también está activo en la prueba
  }
  return tokens;
}

/** Inicia sesión con cada titular; a los que todavía no tienen datos les da permisos, tres cuentas y movimientos. */
export function setup() {
  let titulares = iniciarSesiones();
  const cuentasDe = (t) => { const r = http.get(`${ENTRADA}${LIBRETA.cuentas}`, cabeceras(t)); return r.status === 200 ? r.json('cuentas').length : 0; };
  const nuevos = titulares.filter((t) => cuentasDe(t) < 3);
  const cuentas = { BANCO_A: '2200456789', BANCO_B: '0457812390', BANCO_C: '7788001122' };
  const hasta = new Date(Date.now() + 180 * 86400000).toISOString().slice(0, 10);
  for (const bancoId of Object.keys(cuentas)) {
    for (const [finalidad, alcance] of [['RECOMENDAR_AHORRO', ['SALDOS', 'MOVIMIENTOS']], ['DETECTAR_MOVIMIENTOS_INUSUALES', ['MOVIMIENTOS']]]) {
      for (const grupo of enGrupos(nuevos, 5)) {
        const respuestas = http.batch(grupo.map((t) => ['POST', `${ENTRADA}/v1/consentimientos`,
          JSON.stringify({ bancoId, finalidad, alcance, vigenteHasta: hasta, aceptaTerminos: true }), cabeceras(t, { 'Idempotency-Key': uuid() })]));
        const mal = respuestas.find((r) => r.status !== 201 && r.json('codigo') !== 'CONSENTIMIENTO_YA_VIGENTE');
        if (mal) throw new Error(`Permiso ${finalidad} de ${bancoId}: HTTP ${mal.status} ${mal.body}`);
      }
    }
  }
  if (nuevos.length) sleep(5);   // el servicio de cuentas conoce los permisos por eventos
  for (const grupo of enGrupos(nuevos, 5)) {
    for (let intento = 0; intento < 20; intento++) {
      const faltan = grupo.filter((t) => cuentasDe(t) < 3);
      if (!faltan.length) break;
      http.batch(faltan.flatMap((t) => Object.entries(cuentas).map(([bancoId, numeroCuenta]) =>
        ['POST', `${ENTRADA}/v1/cuentas`, JSON.stringify({ bancoId, numeroCuenta }), cabeceras(t)])));
      sleep(0.3);
    }
    http.batch(grupo.map((t) => ['POST', `${ENTRADA}/v1/sincronizaciones`, '{}', cabeceras(t)]));
  }
  if (nuevos.length) {
    sleep(15);   // detección, alertas y recomendaciones terminan de procesar los movimientos
    titulares = iniciarSesiones();   // el token dura cinco minutos y la preparación ya gastó parte
  }
  const listos = titulares.filter((t) => cuentasDe(t) === 3).length;
  if (listos < USUARIOS) throw new Error(`Solo ${listos} de ${USUARIOS} titulares tienen sus tres cuentas`);
  console.log(`preparado: ${listos} titulares`);
  return { titulares };
}

export default function ({ titulares }) {
  const token = titulares[(__VU - 1) % titulares.length];
  const fase = __ENV.FASE;
  // Uno de cada cuatro mira un mes anterior
  const mes = fase === 'carga' && Math.random() < 0.25 ? MESES[1 + Math.floor(Math.random() * 3)] : MESES[0];
  const respuestas = http.batch(RUTAS.map((ruta) => ['GET', `${ENTRADA}${LIBRETA[ruta]}${ruta === 'gastos' ? mes : ''}`, null,
    { ...cabeceras(token), tags: { ruta, fase, name: ruta } }]));
  if (fase === 'carga') {
    respuestas.forEach((r) => {
      check(r, { 'responde 200': (x) => x.status === 200 });
      if (r.status === 429) limitadas.add(1);
    });
    if (respuestas.every((r) => r.status === 200)) libretas.add(1);
  }
  sleep(0.7 + Math.random() * 0.6);
}

/**
 * Cada consulta dos veces seguidas. probar-carga.ps1 vacía la caché justo antes, así que la primera consulta los saldos a
 * los tres bancos y calcula los gastos desde PostgreSQL, y la segunda sale de Redis.
 */
export function medirCache({ titulares }) {
  const pedir = (token, ruta) => http.get(`${ENTRADA}${LIBRETA[ruta]}${ruta === 'gastos' ? MESES[0] : ''}`, { ...cabeceras(token), tags: { fase: 'cache', name: ruta } });
  for (const token of titulares.slice(0, 30)) {
    tiempos.saldosDeLosBancos.add(pedir(token, 'cuentas').timings.duration);
    tiempos.saldosDeRedis.add(pedir(token, 'cuentas').timings.duration);
    tiempos.gastosDePostgresql.add(pedir(token, 'gastos').timings.duration);
    tiempos.gastosDeRedis.add(pedir(token, 'gastos').timings.duration);
  }
}

/** Resumen corto para la consola y para el registro, y los mismos datos en JSON. */
export function handleSummary({ metrics }) {
  const de = (nombre) => metrics[nombre]?.values;
  const ms = (v) => (v === undefined ? '-' : `${Math.round(v)} ms`);
  const total = de('http_req_duration{fase:carga}');
  const fallidas = de('http_req_failed{fase:carga}');
  if (!total?.count) return { stdout: `\n${NOMBRE}: la preparación falló y no hubo carga\n` };
  const resumen = {
    nombre: NOMBRE, usuarios: USUARIOS, segundos: SEGUNDOS, peticiones: total.count, porSegundo: +(total.count / SEGUNDOS).toFixed(1),
    mediana: Math.round(total.med), p95: Math.round(total['p(95)']), p99: Math.round(total['p(99)']),
    fallidas: fallidas.passes, porcentajeFallidas: +(fallidas.rate * 100).toFixed(2), limitadas: de('peticiones_limitadas')?.count ?? 0,
    libretas: de('libretas_abiertas')?.count ?? 0,
    rutas: Object.fromEntries(RUTAS.map((r) => [r, { mediana: Math.round(de(`http_req_duration{fase:carga,ruta:${r}}`).med), p95: Math.round(de(`http_req_duration{fase:carga,ruta:${r}}`)['p(95)']) }])),
    cache: Object.fromEntries(Object.entries(tiempos).map(([nombre, m]) => [nombre, +(de(m.name)?.med ?? 0).toFixed(1)])),
  };
  const texto = [
    `${NOMBRE}: ${USUARIOS} titulares a la vez durante ${SEGUNDOS} s`,
    `  ${resumen.peticiones} peticiones, ${resumen.porSegundo} por segundo`,
    `  tiempo de respuesta: mediana ${ms(resumen.mediana)}, percentil 95 ${ms(resumen.p95)}, percentil 99 ${ms(resumen.p99)}`,
    `  fallidas: ${resumen.fallidas} (${resumen.porcentajeFallidas} %), limitadas: ${resumen.limitadas}`,
    ...RUTAS.map((r) => `  ${r.padEnd(16)} mediana ${ms(resumen.rutas[r].mediana).padStart(7)}   p95 ${ms(resumen.rutas[r].p95).padStart(7)}`),
    `  sin carga, saldos: ${resumen.cache.saldosDeLosBancos} ms consultando a los tres bancos y ${resumen.cache.saldosDeRedis} ms desde Redis`,
    `  sin carga, gastos: ${resumen.cache.gastosDePostgresql} ms calculados desde PostgreSQL y ${resumen.cache.gastosDeRedis} ms desde Redis`, '',
  ].join('\n');
  const salida = { stdout: `\n${texto}\n` };
  if (__ENV.RESULTADOS) salida[`${__ENV.RESULTADOS}/${NOMBRE}.json`] = JSON.stringify(resumen, null, 2);
  return salida;
}
