import * as SecureStore from 'expo-secure-store';

/** Llavero de iOS o Keystore de Android: cifrado por el teléfono, solo con la pantalla desbloqueada y sin copia de respaldo. */
const OPCIONES: SecureStore.SecureStoreOptions = { keychainAccessible: SecureStore.WHEN_UNLOCKED_THIS_DEVICE_ONLY };

export const almacen = {
  leer: (clave: string) => SecureStore.getItemAsync(clave, OPCIONES).catch(() => null),
  guardar: (clave: string, valor: string) => SecureStore.setItemAsync(clave, valor, OPCIONES),
  borrar: (clave: string) => SecureStore.deleteItemAsync(clave, OPCIONES),
};
