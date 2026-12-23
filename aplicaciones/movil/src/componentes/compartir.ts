import { File, Paths } from 'expo-file-system';
import * as Sharing from 'expo-sharing';

/** Abre el menú del teléfono para guardar o enviar el archivo; la copia temporal se borra al terminar. */
export async function compartir(nombre: string, contenido: string) {
  const archivo = new File(Paths.cache, nombre);
  archivo.create({ overwrite: true });
  archivo.write(contenido);
  try {
    await Sharing.shareAsync(archivo.uri, { mimeType: nombre.endsWith('.csv') ? 'text/csv' : 'application/json' });
  } finally {
    archivo.delete();
  }
}
