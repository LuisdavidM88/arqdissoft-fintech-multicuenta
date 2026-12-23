import * as SecureStore from 'expo-secure-store';
import { pedir } from '../api/cliente';
import { iniciarSesion, cerrarSesion, leerSesion, observarSesion, recuperarSesion, type Sesion } from '../sesion/sesion';
import { fallo, simularServidor, type Peticion } from './servidor';

const TOKEN = '/auth/realms/fintech/protocol/openid-connect/token';
const base64url = (o: unknown) =>
  btoa(String.fromCharCode(...new TextEncoder().encode(JSON.stringify(o)))).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
const idToken = (perfil: object) => `${base64url({ alg: 'RS256' })}.${base64url(perfil)}.firma`;
const ANA = { sub: 't1', given_name: 'Ana', family_name: 'Núñez', email: 'ana@correo.ec', realm_access: { roles: ['cliente'] } };
const tokens = (n: number, vence = 300) => ({ cuerpo: { access_token: `acceso-${n}`, refresh_token: `refresco-${n}`, id_token: idToken(ANA), expires_in: vence } });
const campos = (p: Peticion) => Object.fromEntries(new URLSearchParams(p.cuerpo));

let ultima: Sesion | null | undefined;
beforeEach(() => { ultima = undefined; observarSesion((s) => { ultima = s; }); });

it('inicia sesión con PKCE y guarda en el llavero solo el token de refresco', async () => {
  const { a } = simularServidor({ [`POST ${TOKEN}`]: () => tokens(1) });
  await expect(iniciarSesion()).resolves.toBe(true);
  expect(campos(a(TOKEN)[0])).toEqual({
    client_id: 'movil-fintech', grant_type: 'authorization_code', code: 'codigo', code_verifier: 'verificador', redirect_uri: 'fintechmulticuenta://sesion',
  });
  expect(ultima).toEqual({ id: 't1', nombre: 'Ana Núñez', correo: 'ana@correo.ec', esCliente: true });
  const guardado = jest.mocked(SecureStore.setItemAsync).mock.lastCall![1];
  expect(guardado).toContain('refresco-1');
  expect(guardado).not.toContain('acceso-1');
});

it('usa el token de acceso mientras sirve y al vencer lo renueva una sola vez para todas las peticiones', async () => {
  let n = 1;
  const { a } = simularServidor({
    [`POST ${TOKEN}`]: () => tokens(n++, 1),   // vence dentro del margen: siempre hay que renovar
    'GET /v1/cuentas': () => ({ cuerpo: {} }),
    'GET /v1/alertas': () => ({ cuerpo: [] }),
  });
  await iniciarSesion();
  await Promise.all([pedir('/v1/cuentas'), pedir('/v1/alertas')]);
  expect(a(TOKEN).map((p) => campos(p).grant_type)).toEqual(['authorization_code', 'refresh_token']);
  expect(campos(a(TOKEN)[1]).refresh_token).toBe('refresco-1');
  expect(a('/v1/cuentas')[0].cabeceras.get('Authorization')).toBe('Bearer acceso-2');
  expect(a('/v1/alertas')[0].cabeceras.get('Authorization')).toBe('Bearer acceso-2');
});

it('sin conexión conserva la sesión; si Keycloak ya no la reconoce, la cierra', async () => {
  let responde = true;
  simularServidor({
    [`POST ${TOKEN}`]: (p) => {
      if (campos(p).grant_type === 'authorization_code') return tokens(1, 1);
      if (!responde) throw new TypeError('sin red');
      return { estado: 400, cuerpo: { error: 'invalid_grant' } };
    },
    'GET /v1/cuentas': () => fallo(401, 'NO_AUTENTICADO'),
  });
  await iniciarSesion();
  responde = false;
  await expect(pedir('/v1/cuentas')).rejects.toMatchObject({ codigo: 'SIN_CONEXION' });
  expect(ultima).not.toBeNull();
  await expect(recuperarSesion()).resolves.toMatchObject({ id: 't1' });
  responde = true;
  await expect(pedir('/v1/cuentas')).rejects.toMatchObject({ estado: 401 });
  await Promise.resolve();
  expect(await recuperarSesion()).toBeNull();
});

it('al cerrar sesión borra el llavero y termina la sesión en Keycloak', async () => {
  const salida = '/auth/realms/fintech/protocol/openid-connect/logout';
  const { a } = simularServidor({ [`POST ${TOKEN}`]: () => tokens(7), [`POST ${salida}`]: () => ({ estado: 204 }) });
  await iniciarSesion();
  await cerrarSesion();
  expect(ultima).toBeNull();
  expect(campos(a(salida)[0])).toEqual({ client_id: 'movil-fintech', refresh_token: 'refresco-7' });
  expect(await recuperarSesion()).toBeNull();
});

it('lee nombres con tildes y distingue al personal de soporte', () => {
  expect(leerSesion(idToken({ ...ANA, name: 'Íñigo Muñoz', realm_access: { roles: ['soporte'] } }))).toMatchObject({ nombre: 'Íñigo Muñoz', esCliente: false });
});
