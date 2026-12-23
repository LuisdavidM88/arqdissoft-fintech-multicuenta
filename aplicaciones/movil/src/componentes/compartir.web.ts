/** En el navegador (solo para desarrollo) se descarga el archivo. */
export async function compartir(nombre: string, contenido: string) {
  const enlace = document.createElement('a');
  enlace.href = URL.createObjectURL(new Blob([contenido]));
  enlace.download = nombre;
  enlace.click();
  URL.revokeObjectURL(enlace.href);
}
