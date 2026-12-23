import { http, HttpResponse } from 'msw';
import { conectarBanco, type Conexion } from '../api/conectarBanco';
import { API, cuenta, permiso, servidor } from './servidor';

const conexion: Conexion = {
  bancoId: 'BANCO_A', finalidades: ['CONSOLIDAR_SALDOS', 'RECOMENDAR_AHORRO'], vigenteHasta: '2027-12-22', numeroCuenta: '2200456789',
  llaves: { CONSOLIDAR_SALDOS: 'k1', RECOMENDAR_AHORRO: 'k2', vincular: 'k3', sincronizar: 'k4' },
};
const fallo = (estado: number, codigo: string) =>
  HttpResponse.json({ codigo, mensaje: codigo, status: estado, ruta: '/', fecha: '' }, { status: estado });

function preparar(vincular: () => Response) {
  const permisos: { llave: string | null; cuerpo: unknown }[] = [];
  const llavesVincular: (string | null)[] = [];
  const sincronizados: unknown[] = [];
  servidor.use(
    http.post(`${API}/v1/consentimientos`, async ({ request }) => {
      permisos.push({ llave: request.headers.get('Idempotency-Key'), cuerpo: await request.json() });
      return HttpResponse.json(permiso(), { status: 201 });
    }),
    http.post(`${API}/v1/cuentas`, ({ request }) => { llavesVincular.push(request.headers.get('Idempotency-Key')); return vincular(); }),
    http.post(`${API}/v1/sincronizaciones`, async ({ request }) => {
      sincronizados.push(await request.json());
      return HttpResponse.json({ id: 's', estado: 'COMPLETADA', bancos: [] }, { status: 202 });
    }),
  );
  return { permisos, llavesVincular, sincronizados };
}

it('pide para cada finalidad solo los datos que necesita', async () => {
  const { permisos, sincronizados } = preparar(() => HttpResponse.json(cuenta(), { status: 201 }));
  const pasos: string[] = [];
  await conectarBanco(conexion, (p) => pasos.push(p), 1);
  expect(permisos.map((p) => (p.cuerpo as { alcance: string[] }).alcance)).toEqual([['SALDOS', 'MOVIMIENTOS'], ['MOVIMIENTOS']]);
  expect(permisos.map((p) => p.llave)).toEqual(['k1', 'k2']);
  expect(sincronizados).toEqual([{ bancos: ['BANCO_A'] }]);
  expect(pasos).toEqual(['permisos', 'cuenta', 'movimientos']);
});

it('espera a que el servicio de cuentas conozca el permiso, siempre con la misma llave', async () => {
  let intentos = 0;
  const { llavesVincular } = preparar(() => (++intentos < 3 ? fallo(422, 'SIN_CONSENTIMIENTO') : HttpResponse.json(cuenta(), { status: 201 })));
  await conectarBanco(conexion, () => {}, 1);
  expect(llavesVincular).toEqual(['k3', 'k3', 'k3']);
});

it('no insiste si el banco no reconoce la cuenta', async () => {
  const { llavesVincular } = preparar(() => fallo(422, 'CUENTA_NO_ENCONTRADA_EN_BANCO'));
  await expect(conectarBanco(conexion, () => {}, 1)).rejects.toMatchObject({ codigo: 'CUENTA_NO_ENCONTRADA_EN_BANCO' });
  expect(llavesVincular).toHaveLength(1);
});

it('continúa si el permiso ya existía de un intento anterior', async () => {
  preparar(() => HttpResponse.json(cuenta(), { status: 201 }));
  servidor.use(http.post(`${API}/v1/consentimientos`, () => fallo(409, 'CONSENTIMIENTO_YA_VIGENTE')));
  await expect(conectarBanco(conexion, () => {}, 1)).resolves.toMatchObject({ cuenta: { id: 'c1' } });
});
