/** En el navegador (solo para desarrollo) no hay llavero: se guarda en memoria y se pierde al recargar. */
const memoria = new Map<string, string>();

export const almacen = {
  leer: async (clave: string) => memoria.get(clave) ?? null,
  guardar: async (clave: string, valor: string) => void memoria.set(clave, valor),
  borrar: async (clave: string) => void memoria.delete(clave),
};
