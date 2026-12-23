import { conectarBanco, type Conexion } from '../api/conectarBanco';
import { cuenta, fallo, permiso, simularServidor } from './servidor';

const conexion: Conexion = {
  bancoId: 'BANCO_A', finalidades: ['CONSOLIDAR_SALDOS', 'RECOMENDAR_AHORRO'], vigenteHasta: '2027-12-22', numeroCuenta: '2200456789',
  llaves: { CONSOLIDAR_SALDOS: 'k1', RECOMENDAR_AHORRO: 'k2', vincular: 'k3', sincronizar: 'k4' },
};
const rutas = (vincular: () => { estado?: number; cuerpo?: unknown }) => ({
  'POST /v1/consentimientos': () => ({ estado: 201, cuerpo: permiso() }),
  'POST /v1/cuentas': vincular,
  'POST /v1/sincronizaciones': () => ({ estado: 202, cuerpo: { id: 's', estado: 'COMPLETADA', bancos: [] } }),
});

it('pide para cada finalidad solo los datos que necesita, cada una con su llave', async () => {
  const { a } = simularServidor(rutas(() => ({ estado: 201, cuerpo: cuenta() })));
  await conectarBanco(conexion, () => {}, 1);
  expect(a('/v1/consentimientos').map((p) => JSON.parse(p.cuerpo).alcance)).toEqual([['SALDOS', 'MOVIMIENTOS'], ['MOVIMIENTOS']]);
  expect(a('/v1/consentimientos').map((p) => p.cabeceras.get('Idempotency-Key'))).toEqual(['k1', 'k2']);
});

it('espera a que el servicio de cuentas conozca el permiso, siempre con la misma llave', async () => {
  let intentos = 0;
  const { a } = simularServidor(rutas(() => (++intentos < 3 ? fallo(422, 'SIN_CONSENTIMIENTO') : { estado: 201, cuerpo: cuenta() })));
  await conectarBanco(conexion, () => {}, 1);
  expect(a('/v1/cuentas').map((p) => p.cabeceras.get('Idempotency-Key'))).toEqual(['k3', 'k3', 'k3']);
});

it('no insiste si el banco no reconoce la cuenta', async () => {
  const { a } = simularServidor(rutas(() => fallo(422, 'CUENTA_NO_ENCONTRADA_EN_BANCO')));
  await expect(conectarBanco(conexion, () => {}, 1)).rejects.toMatchObject({ codigo: 'CUENTA_NO_ENCONTRADA_EN_BANCO' });
  expect(a('/v1/cuentas')).toHaveLength(1);
});
