import { http, HttpResponse } from 'msw';
import { setupServer } from 'msw/node';
import type { Alerta, Consentimiento, Cuenta, Movimiento } from '../api/tipos';

export const API = 'http://localhost:8080';
export const servidor = setupServer();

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

/** Respuestas de un titular con una cuenta, un movimiento inusual y todos sus servicios funcionando. */
export const todoFunciona = () => [
  http.get(`${API}/v1/cuentas`, () => HttpResponse.json({ saldoConsolidado: { monto: 1380.77, moneda: 'USD' }, cuentas: [cuenta()] })),
  http.get(`${API}/v1/movimientos`, () => HttpResponse.json({ pagina: 1, tamanoPagina: 8, total: 1, elementos: [movimiento()] })),
  http.get(`${API}/v1/alertas`, () => HttpResponse.json([alerta()])),
  http.get(`${API}/v1/reglas`, () => HttpResponse.json([])),
  http.get(`${API}/v1/consentimientos`, () => HttpResponse.json([permiso()])),
  http.get(`${API}/v1/tablero/recomendaciones`, () => HttpResponse.json([{
    id: 'r1', estrategia: 'SUSCRIPCION_DUPLICADA', titulo: 'Pagas Netflix en dos bancos', descripcion: 'Quédate con una.',
    ahorroEstimadoMensual: { monto: 10.99, moneda: 'USD' }, estado: 'NUEVA', generadaEn: '2026-12-20T00:00:00Z' }])),
  http.get(`${API}/v1/tablero/gastos`, () => HttpResponse.json({ mes: '2026-12', total: { monto: 100, moneda: 'USD' }, categorias: [
    { categoria: 'SALUD', total: { monto: 25, moneda: 'USD' }, porcentaje: 25 },
    { categoria: 'COMPRAS', total: { monto: 75, moneda: 'USD' }, porcentaje: 75 }] })),
  http.get(`${API}/v1/titular/datos`, () => HttpResponse.json({ titularId: 't1', nombre: 'Ana', correo: 'ana@correo.ec', telefono: null, consentimientos: [], cuentas: [], generadoEn: '2026-12-20T00:00:00Z' })),
  http.get(`${API}/v1/titular/solicitudes`, () => HttpResponse.json([])),
  http.get(`${API}/v1/titular/auditoria`, () => HttpResponse.json([])),
];

export const noDisponible = () =>
  HttpResponse.json({ codigo: 'SERVICIO_NO_DISPONIBLE', mensaje: 'Esta parte de la plataforma no está disponible en este momento.', status: 503, ruta: '/', fecha: '' }, { status: 503 });
