import Constants from 'expo-constants';

/**
 * Dirección del API Gateway. Durante el desarrollo es la misma computadora que entrega la aplicación al teléfono; al
 * publicarla se fija con EXPO_PUBLIC_URL_API.
 */
function urlDelGateway(): string {
  if (process.env.EXPO_PUBLIC_URL_API) {
    return process.env.EXPO_PUBLIC_URL_API;
  }
  const computadora = Constants.expoConfig?.hostUri?.split(':')[0];
  return `http://${computadora ?? 'localhost'}:8080`;
}

export const URL_API = urlDelGateway();

/** Identificador del proyecto en Expo. Sin él no hay notificaciones push reales (ver avisos/telefono.ts). */
export const PROYECTO_EXPO: string | undefined = Constants.expoConfig?.extra?.eas?.projectId;
