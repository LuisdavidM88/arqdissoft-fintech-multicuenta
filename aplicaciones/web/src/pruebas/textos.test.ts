import type { RegistroAuditoria } from '../api/tipos';
import { conSigno, detalleDe, dolares, fecha, fechaYHora, hoy, queHizo, quien, senales, sumarDias, sumarMeses } from '../textos';

const registro = (cambios: Partial<RegistroAuditoria>) =>
  ({ id: '1', titularId: 't', actor: 'titular', accion: 'CONSULTA', recurso: 'titular/datos', fecha: '2026-12-22T00:00:00Z', ...cambios }) as RegistroAuditoria;

it('muestra las fechas en hora de Ecuador', () => {
  expect(fecha('2026-12-15T03:00:00Z')).toBe('14/12/2026');
  expect(fecha('2027-12-22')).toBe('22/12/2027');
  expect(fechaYHora('2026-12-14T07:17:00Z')).toBe('14 dic 2026, 02:17');
  expect(hoy(new Date('2026-12-23T03:00:00Z'))).toBe('2026-12-22');
});

it('suma meses y días sin salirse del mes', () => {
  expect(sumarMeses('2026-08-31', 6)).toBe('2027-02-28');
  expect(sumarMeses('2026-12-22', 12)).toBe('2027-12-22');
  expect(sumarMeses('2026-01-01', -1)).toBe('2025-12-01');
  expect(sumarDias('2026-12-31', 1)).toBe('2027-01-01');
});

it('escribe los montos como en Ecuador', () => {
  expect(dolares(4258.06)).toBe('$4.258,06');
  expect(dolares(-5)).toBe('−$5,00');
  expect(conSigno('Gastas 1.360,00 USD y podrías bajar 72,10 USD')).toBe('Gastas $1.360,00 y podrías bajar $72,10');
  expect(senales('Supera los 200,00 USD de tu regla; Comercio nuevo')).toEqual(['Supera los $200,00 de tu regla', 'Comercio nuevo']);
});

it('explica la auditoría en palabras del titular', () => {
  expect(quien('titular', true)).toBe('Tú');
  expect(quien('soporte:7c1e', true)).toBe('Analista de soporte');
  expect(queHizo(registro({ accion: 'REVOCACION', recurso: 'consentimiento/BANCO_B' }))).toBe('Retiro de un permiso del Banco B');
  expect(queHizo(registro({ accion: 'ELIMINACION', recurso: 'titular/cuenta-de-acceso' }))).toBe('Borrado del usuario de inicio de sesión');
  expect(detalleDe(registro({ finalidad: 'RECOMENDAR_AHORRO', detalle: 'Alcance [MOVIMIENTOS], vigente hasta 2027-12-22' })))
    .toBe('Recomendarte cómo ahorrar. Movimientos, hasta el 22/12/2027');
  expect(detalleDe(registro({ detalle: 'Motivo: TITULAR' }))).toBe('Lo pidió el titular');
});
