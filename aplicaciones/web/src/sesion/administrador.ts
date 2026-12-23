import { InMemoryWebStorage, UserManager, WebStorageStateStore } from 'oidc-client-ts';
import { usarCredenciales } from '../api/cliente';
import { URL_API } from '../configuracion';

const ORIGEN = window.location.origin;
/** Solo recuerda que esta pestaña tenía sesión; no guarda ningún dato ni token. */
const SENAL = 'multicuenta.sesion';

/**
 * Inicio de sesión con Keycloak: Authorization Code con PKCE. Los tokens viven solo en la memoria de la página, así un
 * script ajeno no los encuentra en el almacenamiento del navegador. Al recargar, se recupera la sesión con Keycloak
 * sin volver a pedir la clave.
 */
export const administrador = new UserManager({
  authority: `${URL_API}/auth/realms/fintech`,
  client_id: 'web-fintech',
  redirect_uri: `${ORIGEN}/sesion`,
  post_logout_redirect_uri: `${ORIGEN}/`,
  scope: 'openid profile email cuentas titular',
  userStore: new WebStorageStateStore({ store: new InMemoryWebStorage() }),
  stateStore: new WebStorageStateStore({ store: window.sessionStorage }),
  automaticSilentRenew: true,
  monitorSession: false,
});

function recordar(activa: boolean) {
  try {
    if (activa) sessionStorage.setItem(SENAL, '1');
    else sessionStorage.removeItem(SENAL);
  } catch {
    // Sin almacenamiento solo se pierde la recuperación automática al recargar
  }
}

function habiaSesion() {
  try {
    return sessionStorage.getItem(SENAL) === '1';
  } catch {
    return false;
  }
}

const rutaActual = () => window.location.pathname + window.location.search;

export const iniciarSesion = (ruta = '/') => administrador.signinRedirect({ state: { ruta } });
export const crearCuenta = () => administrador.signinRedirect({ state: { ruta: '/' }, prompt: 'create' });

export async function cerrarSesion() {
  recordar(false);
  await administrador.signoutRedirect();
}

let renovacion: Promise<string | null> | null = null;
/** El token de refresco sirve una sola vez: si varias peticiones vencen juntas, comparten la misma renovación. */
function renovar() {
  renovacion ??= administrador
    .signinSilent()
    .then((usuario) => usuario?.access_token ?? null, () => null)
    .finally(() => { renovacion = null; });
  return renovacion;
}

usarCredenciales({
  token: async () => (await administrador.getUser())?.access_token ?? null,
  renovar,
  alVencer: () => {
    recordar(false);
    void administrador.removeUser();
  },
});

export type Arranque = 'listo' | 'redirigiendo';

/** Se ejecuta una sola vez, antes de dibujar la aplicación. */
export async function arrancar(): Promise<Arranque> {
  if (window.location.pathname === '/sesion') {
    let ruta = '/';
    try {
      const usuario = await administrador.signinRedirectCallback();
      recordar(true);
      ruta = (usuario.state as { ruta?: string } | undefined)?.ruta ?? '/';
    } catch {
      recordar(false);   // canceló, la sesión de Keycloak terminó o se abrió /sesion directamente
    }
    window.history.replaceState(null, '', ruta);
    return 'listo';
  }
  if (habiaSesion()) {
    recordar(false);
    try {
      await administrador.signinRedirect({ prompt: 'none', state: { ruta: rutaActual() } });
      return 'redirigiendo';
    } catch {
      return 'listo';   // Keycloak no responde: se muestra la entrada
    }
  }
  return 'listo';
}
