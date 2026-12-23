import { Alert } from 'react-native';

interface Pregunta { titulo: string; texto: string; accion: string; alConfirmar: () => void }

/** Pregunta con el diálogo propio de cada sistema antes de borrar algo. */
export function confirmar({ titulo, texto, accion, alConfirmar }: Pregunta) {
  Alert.alert(titulo, texto, [
    { text: 'Cancelar', style: 'cancel' },
    { text: accion, style: 'destructive', onPress: alConfirmar },
  ]);
}
