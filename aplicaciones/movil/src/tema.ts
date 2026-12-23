import type { BancoId } from './api/tipos';

/** Los mismos colores y letras de la aplicación web. */
export const COLOR = {
  papel: '#e9efee', hoja: '#ffffff', tinta: '#10282b', suave: '#4c6467', renglon: '#d5dfdd', borde: '#7d9396',
  lomo: '#10363f', lomoClaro: '#b9d0d1', accion: '#12505c', consejo: '#dbe8e7', resaltador: '#ffe45c',
  peligro: '#a3271c', peligroFondo: '#fbecea', bien: '#1c6b45', blanco: '#ffffff',
} as const;

export const COLOR_BANCO: Record<BancoId, string> = { BANCO_A: '#1d5fa8', BANCO_B: '#d9661f', BANCO_C: '#15967f' };

export const LETRA = {
  titulo: 'ZillaSlab_600SemiBold',
  texto: 'AtkinsonHyperlegibleNext_400Regular',
  fuerte: 'AtkinsonHyperlegibleNext_700Bold',
} as const;
