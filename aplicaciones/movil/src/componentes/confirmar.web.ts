/** Alert no existe en el navegador (solo para desarrollo). */
export function confirmar({ titulo, texto, alConfirmar }: { titulo: string; texto: string; accion: string; alConfirmar: () => void }) {
  if (window.confirm(`${titulo}\n\n${texto}`)) {
    alConfirmar();
  }
}
