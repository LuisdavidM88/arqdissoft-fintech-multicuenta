import { pedir } from '../api/cliente';

/** En el navegador (solo para desarrollo) no hay notificaciones: se registra el dispositivo y se guarda en memoria. */
let registro: { titularId: string; desde: string } | null = null;

export const leerRegistro = async (titularId: string) => (registro?.titularId === titularId ? registro : null);

export async function activarAvisos(titularId: string) {
  await pedir('/v1/alertas/dispositivos', { metodo: 'POST', cuerpo: { plataforma: 'android', tokenPush: 'ExponentPushToken[local-navegador]' } });
  registro = { titularId, desde: new Date().toISOString() };
  return registro;
}

export const muestraElTelefono = false;
export const mostrarAlerta = async () => {};
export const recordarMostrada = async () => {};
