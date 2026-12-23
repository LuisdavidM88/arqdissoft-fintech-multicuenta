import * as Notifications from 'expo-notifications';
import { randomUUID } from 'expo-crypto';
import { Platform } from 'react-native';
import { almacen } from '../almacen';
import { ErrorApi, pedir } from '../api/cliente';
import type { Alerta } from '../api/tipos';
import { PROYECTO_EXPO } from '../configuracion';
import { dolares, senales } from '../textos';

const CLAVE = 'avisos';
const CANAL = 'alertas';

/** mostradaHasta: fecha de la última alerta mostrada, para no repetir el aviso cuando la aplicación se vuelve a abrir. */
interface Registro { titularId: string; desde: string; mostradaHasta?: string }

Notifications.setNotificationHandler({
  handleNotification: async () => ({ shouldShowBanner: true, shouldShowList: true, shouldPlaySound: true, shouldSetBadge: false }),
});

export async function leerRegistro(titularId: string): Promise<Registro | null> {
  const texto = await almacen.leer(CLAVE);
  const registro = texto ? (JSON.parse(texto) as Registro) : null;
  return registro?.titularId === titularId ? registro : null;
}

/** Pide permiso al titular y registra este teléfono en el servicio de alertas. Devuelve null si no dio permiso. */
export async function activarAvisos(titularId: string): Promise<Registro | null> {
  if (Platform.OS === 'android') {
    await Notifications.setNotificationChannelAsync(CANAL, { name: 'Movimientos inusuales', importance: Notifications.AndroidImportance.HIGH });
  }
  const { granted } = await Notifications.requestPermissionsAsync();
  if (!granted) {
    return null;
  }
  try {
    await pedir('/v1/alertas/dispositivos', {
      metodo: 'POST', cuerpo: { plataforma: Platform.OS === 'ios' ? 'ios' : 'android', tokenPush: await identificador() },
    });
  } catch (error) {
    if (!(error instanceof ErrorApi && error.codigo === 'DISPOSITIVO_YA_REGISTRADO')) {
      throw error;
    }
  }
  const registro = { titularId, desde: new Date().toISOString() };
  await almacen.guardar(CLAVE, JSON.stringify(registro));
  return registro;
}

/**
 * Con un proyecto de Expo configurado es el identificador real y el aviso llega aunque la aplicación esté cerrada. En el
 * entorno local el servicio de push es simulado: se registra un identificador de prueba y el aviso lo muestra el propio
 * teléfono cuando la aplicación encuentra la alerta (mostrarAlerta).
 */
async function identificador(): Promise<string> {
  if (PROYECTO_EXPO) {
    return (await Notifications.getExpoPushTokenAsync({ projectId: PROYECTO_EXPO })).data;
  }
  const guardado = await almacen.leer('telefono');
  const id = guardado ?? randomUUID();
  if (!guardado) {
    await almacen.guardar('telefono', id);
  }
  return `ExponentPushToken[local-${id}]`;
}

export async function recordarMostrada(titularId: string, mostradaHasta: string) {
  const registro = await leerRegistro(titularId);
  if (registro) {
    await almacen.guardar(CLAVE, JSON.stringify({ ...registro, mostradaHasta }));
  }
}

export const muestraElTelefono = !PROYECTO_EXPO;

export function mostrarAlerta(alerta: Alerta) {
  return Notifications.scheduleNotificationAsync({
    content: {
      title: 'Movimiento por revisar',
      body: `${alerta.comercio ? `${alerta.comercio}: ` : ''}${dolares(alerta.importe.monto)}. ${senales(alerta.motivo)[0]}.`,
      data: { alertaId: alerta.id },
    },
    trigger: Platform.OS === 'android' ? { channelId: CANAL } : null,
  });
}
