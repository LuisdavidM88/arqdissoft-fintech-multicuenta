import { StyleSheet } from 'react-native';
import { SafeAreaView } from 'react-native-safe-area-context';
import { cerrarSesion } from '../sesion/sesion';
import { Boton, Hoja, Texto, Titulo } from './basicos';

/** El personal de soporte trabaja en la web; el móvil es para los titulares de las cuentas. */
export function SoloTitulares() {
  return (
    <SafeAreaView style={estilos.todo}>
      <Hoja>
        <Titulo>Esta aplicación es para titulares</Titulo>
        <Texto>Tu usuario es de soporte. Las solicitudes y la auditoría se atienden en la aplicación web.</Texto>
        <Boton onPress={() => void cerrarSesion()}>Cerrar sesión</Boton>
      </Hoja>
    </SafeAreaView>
  );
}

const estilos = StyleSheet.create({ todo: { flex: 1, justifyContent: 'center', padding: 20 } });
