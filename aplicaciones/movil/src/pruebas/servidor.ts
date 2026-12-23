import type { Alerta, Consentimiento, Cuenta, Movimiento, Recomendacion } from '../api/tipos';

export const API = 'http://localhost:8080';

export interface Peticion { metodo: string; ruta: string; consulta: URLSearchParams; cabeceras: Headers; cuerpo: string }
type Respuesta = { estado?: number; cuerpo?: unknown };
type Atender = (peticion: Peticion) => Respuesta | Promise<Respuesta>;

/** Reemplaza la red: atiende por «MÉTODO /ruta» y guarda lo que se pidió. Lo no previsto falla como sin conexión. */
export function simularServidor(rutas: Record<string, Atender>) {
  const peticiones: Peticion[] = [];
  globalThis.fetch = jest.fn(async (entrada: RequestInfo | URL, opciones: RequestInit = {}) => {
    const url = new URL(String(entrada));
    const peticion: Peticion = {
      metodo: opciones.method ?? 'GET', ruta: url.pathname, consulta: url.searchParams,
      cabeceras: new Headers(opciones.headers), cuerpo: String(opciones.body ?? ''),
    };
    peticiones.push(peticion);
    const atender = rutas[`${peticion.metodo} ${peticion.ruta}`];
    if (!atender) throw new TypeError(`Sin conexión: ${peticion.metodo} ${peticion.ruta}`);
    const { estado = 200, cuerpo } = await atender(peticion);
    return new Response(estado === 204 ? null : JSON.stringify(cuerpo ?? {}), { status: estado });
  }) as typeof fetch;
  return { peticiones, a: (ruta: string) => peticiones.filter((p) => p.ruta === ruta) };
}

export const fallo = (estado: number, codigo: string) => ({ estado, cuerpo: { codigo, mensaje: `Mensaje de ${codigo}`, status: estado, ruta: '/', fecha: '' } });

export const cuenta = (cambios: Partial<Cuenta> = {}): Cuenta => ({
  id: 'c1', bancoId: 'BANCO_A', tipo: 'AHORROS', numeroEnmascarado: '****6789', alias: 'Sueldo',
  saldo: { monto: 1380.77, moneda: 'USD' }, fuenteSaldo: 'BANCO', esReciente: true,
  saldoObtenidoEn: '2026-12-23T02:00:00Z', vinculadaEn: '2026-12-20T00:00:00Z', ...cambios,
});

export const movimiento = (cambios: Partial<Movimiento> = {}): Movimiento => ({
  id: 'm1', cuentaId: 'c1', bancoId: 'BANCO_A', fecha: '2026-12-14T07:17:00Z', tipo: 'DEBITO',
  importe: { monto: 1850, moneda: 'USD' }, descripcion: 'TECNO IMPORT GYE', comercio: 'Tecno Import', categoria: '', ...cambios,
});

export const alerta = (cambios: Partial<Alerta> = {}): Alerta => ({
  id: 'a1', movimientoId: 'm1', reglaId: null, bancoId: 'BANCO_A', motivo: 'El monto supera 65 veces tu promedio; Monto elevado',
  importe: { monto: 1850, moneda: 'USD' }, comercio: 'Tecno Import', fechaMovimiento: '2026-12-14T07:17:00Z',
  creadaEn: '2026-12-14T07:18:00Z', leida: false, reconocida: false, ...cambios,
});

export const permiso = (cambios: Partial<Consentimiento> = {}): Consentimiento => ({
  id: 'p1', bancoId: 'BANCO_A', finalidad: 'CONSOLIDAR_SALDOS', alcance: ['SALDOS', 'MOVIMIENTOS'], estado: 'VIGENTE',
  otorgadoEn: '2026-12-20T00:00:00Z', vigenteHasta: '2027-12-20', revocadoEn: null, ...cambios,
});

export const recomendacion = (cambios: Partial<Recomendacion> = {}): Recomendacion => ({
  id: 'r1', tipo: 'SUSCRIPCION_DUPLICADA', titulo: 'Separa 360,00 USD apenas recibas tus ingresos', descripcion: 'En los últimos 30 días ingresaron 1.800,00 USD.',
  ahorroEstimadoMensual: { monto: 360, moneda: 'USD' }, estado: 'NUEVA', generadaEn: '2026-12-23T00:00:00Z', ...cambios,
} as Recomendacion);

/** Un titular con una cuenta, un movimiento inusual y todos los servicios funcionando. */
export const todoFunciona = (): Record<string, Atender> => ({
  'GET /v1/cuentas': () => ({ cuerpo: { saldoConsolidado: { monto: 1380.77, moneda: 'USD' }, cuentas: [cuenta()] } }),
  'GET /v1/movimientos': () => ({ cuerpo: { pagina: 1, tamanoPagina: 30, total: 1, elementos: [movimiento()] } }),
  'GET /v1/alertas': () => ({ cuerpo: [alerta()] }),
  'GET /v1/reglas': () => ({ cuerpo: [] }),
  'GET /v1/consentimientos': () => ({ cuerpo: [permiso()] }),
  'GET /v1/tablero/recomendaciones': () => ({ cuerpo: [] }),
  'GET /v1/tablero/gastos': () => ({ cuerpo: { mes: '2026-12', total: { monto: 0, moneda: 'USD' }, categorias: [] } }),
  'GET /v1/titular/datos': () => ({ cuerpo: { titularId: 't1', nombre: 'Ana', correo: 'ana@correo.ec', telefono: null, consentimientos: [], cuentas: [], generadoEn: '' } }),
});
