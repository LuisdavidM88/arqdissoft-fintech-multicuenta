import { AuthRequest, makeRedirectUri, type DiscoveryDocument } from 'expo-auth-session';
import { almacen } from '../almacen';
import { ErrorApi, usarCredenciales } from '../api/cliente';
import { URL_API } from '../configuracion';

const OPENID = `${URL_API}/auth/realms/fintech/protocol/openid-connect`;
const KEYCLOAK: DiscoveryDocument = { authorizationEndpoint: `${OPENID}/auth`, tokenEndpoint: `${OPENID}/token` };
const CLIENTE = 'movil-fintech';
const CLAVE = 'sesion';
/** Se renueva un poco antes de que venza, para no enviar un token que caduque en el camino. */
const MARGEN_MS = 20_000;

export interface Sesion {
  id: string;
  nombre: string;
  correo: string;
  esCliente: boolean;
}

interface Tokens { access_token: string; refresh_token: string; id_token?: string; expires_in: number }

/** Lo único que se guarda en el teléfono: el token de refresco y a quién pertenece. El de acceso vive en memoria. */
interface Guardado { refresco: string; sesion: Sesion }

let guardado: Guardado | null = null;
let acceso: { token: string; vence: number } | null = null;
let alCambiar: (sesion: Sesion | null) => void = () => {};

export const observarSesion = (observador: typeof alCambiar) => { alCambiar = observador; };

/** Recupera la sesión del llavero al abrir la aplicación. No necesita conexión. */
export async function recuperarSesion(): Promise<Sesion | null> {
  const texto = await almacen.leer(CLAVE);
  guardado = texto ? (JSON.parse(texto) as Guardado) : null;
  return guardado?.sesion ?? null;
}

/**
 * Inicio de sesión con Keycloak: Authorization Code con PKCE. La clave se escribe en el navegador del sistema, nunca en
 * la aplicación. Devuelve false si la persona cerró la ventana.
 */
export async function iniciarSesion(registro = false): Promise<boolean> {
  const redirectUri = makeRedirectUri({ scheme: 'fintechmulticuenta', path: 'sesion' });
  const peticion = new AuthRequest({
    clientId: CLIENTE,
    redirectUri,
    scopes: ['openid', 'profile', 'email', 'cuentas', 'titular'],
    ...(registro && { extraParams: { prompt: 'create' } }),
  });
  const respuesta = await peticion.promptAsync(KEYCLOAK, { preferEphemeralSession: true });
  if (respuesta.type !== 'success') {
    if (respuesta.type === 'error') {
      throw new Error('No se pudo iniciar sesión. Intenta otra vez.');
    }
    return false;
  }
  const tokens = await pedirTokens({
    grant_type: 'authorization_code', code: respuesta.params.code, redirect_uri: redirectUri, code_verifier: peticion.codeVerifier ?? '',
  });
  if (!tokens) {
    throw new Error('El inicio de sesión venció. Intenta otra vez.');
  }
  await recibir(tokens);
  alCambiar(guardado?.sesion ?? null);
  return true;
}

export async function cerrarSesion() {
  const refresco = guardado?.refresco;
  await olvidar();
  if (refresco) {
    // Termina también la sesión en Keycloak; si no hay conexión, allá vence sola por inactividad
    await publicar(`${OPENID}/logout`, { client_id: CLIENTE, refresh_token: refresco }).catch(() => {});
  }
}

async function olvidar() {
  guardado = null;
  acceso = null;
  await almacen.borrar(CLAVE);
  alCambiar(null);
}

let renovacion: Promise<string | null> | null = null;
/** El token de refresco sirve una sola vez: si varias peticiones vencen juntas, comparten la misma renovación. */
function renovar(): Promise<string | null> {
  renovacion ??= intentarRenovar().finally(() => { renovacion = null; });
  return renovacion;
}

async function intentarRenovar() {
  if (!guardado) {
    return null;
  }
  const tokens = await pedirTokens({ grant_type: 'refresh_token', refresh_token: guardado.refresco });
  if (!tokens) {
    return null;
  }
  await recibir(tokens);
  return tokens.access_token;
}

async function recibir(tokens: Tokens) {
  acceso = { token: tokens.access_token, vence: Date.now() + tokens.expires_in * 1000 };
  const sesion = tokens.id_token ? leerSesion(tokens.id_token) : guardado?.sesion;
  if (sesion) {
    guardado = { refresco: tokens.refresh_token, sesion };
    await almacen.guardar(CLAVE, JSON.stringify(guardado));
  }
}

/** null si Keycloak ya no reconoce la sesión; si no hay conexión lanza un error y la sesión se conserva. */
async function pedirTokens(campos: Record<string, string>): Promise<Tokens | null> {
  let respuesta: Response;
  try {
    respuesta = await publicar(KEYCLOAK.tokenEndpoint!, { client_id: CLIENTE, ...campos });
  } catch {
    throw new ErrorApi(0, 'SIN_CONEXION', 'No hay conexión con la plataforma. Revisa tu Internet e intenta otra vez.');
  }
  if (respuesta.ok) {
    return (await respuesta.json()) as Tokens;
  }
  if (respuesta.status === 400 || respuesta.status === 401) {
    return null;
  }
  throw new ErrorApi(respuesta.status === 429 ? 429 : 503, 'IDENTIDAD_NO_DISPONIBLE',
    'El inicio de sesión no está disponible en este momento. Intenta más tarde.');
}

const publicar = (url: string, campos: Record<string, string>) =>
  fetch(url, {
    method: 'POST',
    headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
    body: Object.entries(campos).map(([c, v]) => `${c}=${encodeURIComponent(v)}`).join('&'),
  });

interface Perfil { sub: string; name?: string; given_name?: string; family_name?: string; email?: string; realm_access?: { roles?: string[] } }

/** El token llegó directamente de Keycloak; aquí solo se lee para mostrar el nombre. Quien lo valida es el gateway. */
export function leerSesion(idToken: string): Sesion {
  const base64 = idToken.split('.')[1].replace(/-/g, '+').replace(/_/g, '/');
  const texto = decodeURIComponent(
    Array.from(atob(base64), (c) => `%${c.charCodeAt(0).toString(16).padStart(2, '0')}`).join(''));
  const perfil = JSON.parse(texto) as Perfil;
  return {
    id: perfil.sub,
    nombre: perfil.name ?? [perfil.given_name, perfil.family_name].filter(Boolean).join(' '),
    correo: perfil.email ?? '',
    esCliente: perfil.realm_access?.roles?.includes('cliente') ?? false,
  };
}

usarCredenciales({
  token: async () => (acceso && acceso.vence - MARGEN_MS > Date.now() ? acceso.token : renovar()),
  renovar,
  alVencer: () => void olvidar(),
});
