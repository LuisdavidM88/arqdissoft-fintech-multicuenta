import { URL_API } from '../configuracion';
import type { CuerpoError } from './tipos';

/** Error de la API con el esquema del contrato. `estado` 0 significa que no hubo conexión. */
export class ErrorApi extends Error {
  constructor(
    readonly estado: number,
    readonly codigo: string,
    mensaje: string,
    readonly esperarSegundos: number | null = null,
  ) {
    super(mensaje);
    this.name = 'ErrorApi';
  }

  /** Vale la pena repetir la misma petición: el servicio estaba ocupado o caído. */
  get esPasajero() {
    return this.estado === 0 || this.estado === 429 || this.estado === 503;
  }
}

interface Opciones {
  metodo?: 'GET' | 'POST' | 'PUT' | 'PATCH' | 'DELETE';
  consulta?: Record<string, string | number | boolean | undefined>;
  cuerpo?: unknown;
  /** Misma llave en cada reintento de una acción: el servidor no la duplica. */
  llave?: string;
}

interface Credenciales {
  token: () => Promise<string | null>;
  renovar: () => Promise<string | null>;
  alVencer: () => void;
}

let credenciales: Credenciales = { token: async () => null, renovar: async () => null, alVencer: () => {} };

/** La sesión (Keycloak) entrega aquí el token; el resto de la aplicación nunca lo ve. */
export function usarCredenciales(nuevas: Credenciales) {
  credenciales = nuevas;
}

export async function pedir<T>(ruta: string, opciones: Opciones = {}): Promise<T> {
  const respuesta = await enviar(ruta, opciones);
  if (respuesta.status === 204) {
    return undefined as T;
  }
  return (await respuesta.json()) as T;
}

export async function descargar(ruta: string, opciones: Opciones = {}): Promise<string> {
  return (await enviar(ruta, opciones)).text();
}

async function enviar(ruta: string, opciones: Opciones): Promise<Response> {
  let respuesta = await llamar(ruta, opciones, await credenciales.token());
  if (respuesta.status === 401) {
    const renovado = await credenciales.renovar();
    if (renovado) {
      respuesta = await llamar(ruta, opciones, renovado);
    }
    if (respuesta.status === 401) {
      credenciales.alVencer();
    }
  }
  if (!respuesta.ok) {
    throw await leerError(respuesta);
  }
  return respuesta;
}

async function llamar(ruta: string, opciones: Opciones, token: string | null): Promise<Response> {
  const url = new URL(URL_API + ruta);
  for (const [nombre, valor] of Object.entries(opciones.consulta ?? {})) {
    if (valor !== undefined && valor !== '') {
      url.searchParams.set(nombre, String(valor));
    }
  }
  const cabeceras = new Headers({ Accept: 'application/json' });
  if (token) {
    cabeceras.set('Authorization', `Bearer ${token}`);
  }
  if (opciones.llave) {
    cabeceras.set('Idempotency-Key', opciones.llave);
  }
  if (opciones.cuerpo !== undefined) {
    cabeceras.set('Content-Type', 'application/json');
  }
  try {
    return await fetch(url.toString(), {
      method: opciones.metodo ?? 'GET',
      headers: cabeceras,
      body: opciones.cuerpo === undefined ? undefined : JSON.stringify(opciones.cuerpo),
    });
  } catch {
    throw new ErrorApi(0, 'SIN_CONEXION', 'No hay conexión con la plataforma. Revisa tu Internet e intenta otra vez.');
  }
}

async function leerError(respuesta: Response): Promise<ErrorApi> {
  const esperar = Number(respuesta.headers.get('Retry-After')) || null;
  try {
    const cuerpo = (await respuesta.json()) as CuerpoError;
    return new ErrorApi(respuesta.status, cuerpo.codigo, cuerpo.mensaje, esperar);
  } catch {
    return new ErrorApi(respuesta.status, 'ERROR', 'La plataforma no pudo completar la operación. Intenta más tarde.', esperar);
  }
}
