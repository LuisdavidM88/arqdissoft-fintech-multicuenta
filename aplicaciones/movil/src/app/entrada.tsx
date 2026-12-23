import { useState } from 'react';
import { ScrollView, StyleSheet, View } from 'react-native';
import { SafeAreaView, useSafeAreaInsets } from 'react-native-safe-area-context';
import type { Alerta, Movimiento } from '../api/tipos';
import { mensajeDe } from '../componentes/avisos';
import { Boton, Falla, Hoja, Texto, Titulo } from '../componentes/basicos';
import { Renglon } from '../componentes/Renglon';
import { iniciarSesion } from '../sesion/sesion';
import { COLOR } from '../tema';

const usd = (monto: number) => ({ monto, moneda: 'USD' });
const EJEMPLO = [
  { id: '1', bancoId: 'BANCO_A', fecha: '2026-12-16T15:20:00Z', tipo: 'DEBITO', importe: usd(73.1), comercio: 'Supermercado' },
  { id: '2', bancoId: 'BANCO_C', fecha: '2026-12-15T17:00:00Z', tipo: 'CREDITO', importe: usd(1200), comercio: 'Sueldo' },
  { id: '3', bancoId: 'BANCO_B', fecha: '2026-12-14T07:17:00Z', tipo: 'DEBITO', importe: usd(1850), comercio: 'Compra por Internet' },
] as Movimiento[];
const ALERTA = { motivo: 'es mucho más alto que tus gastos habituales' } as Alerta;

export default function Entrada() {
  const [abriendo, setAbriendo] = useState(false);
  const [falla, setFalla] = useState('');
  const { bottom } = useSafeAreaInsets();
  const ir = (registro: boolean) => {
    setFalla('');
    setAbriendo(true);
    iniciarSesion(registro).catch((error) => setFalla(mensajeDe(error))).finally(() => setAbriendo(false));
  };
  return (
    <SafeAreaView edges={['top', 'left', 'right']} style={estilos.todo}>
      <ScrollView contentContainerStyle={estilos.contenido}>
        <Titulo style={estilos.claro}>Multicuenta</Titulo>
        <View style={estilos.texto}>
          <Titulo nivel={1} style={[estilos.claro, estilos.grande]}>Todos tus bancos en una sola libreta</Titulo>
          <Texto style={estilos.tenue}>Mira juntos tus saldos y movimientos, y recibe un aviso cuando algo no parezca tuyo.</Texto>
        </View>
        <Hoja>
          <View accessible accessibilityLabel="Ejemplo de libreta con datos ficticios. Un movimiento inusual aparece resaltado.">
            {EJEMPLO.map((m) => <Renglon key={m.id} movimiento={m} alerta={m.id === '3' ? ALERTA : undefined} />)}
          </View>
          <Texto chico suave>Ejemplo con datos ficticios. Lo resaltado es un movimiento por revisar.</Texto>
        </Hoja>
      </ScrollView>
      <View style={[estilos.pie, { paddingBottom: 20 + bottom }]}>
        {falla !== '' && <Falla><Texto>{falla}</Texto></Falla>}
        <Boton ocupado={abriendo} onPress={() => ir(false)}>Iniciar sesión</Boton>
        <Boton clase="claro" ocupado={abriendo} onPress={() => ir(true)}>Crear cuenta</Boton>
        <Texto chico suave>Tú decides qué banco conectar y para qué. Puedes retirar cada permiso cuando quieras.</Texto>
      </View>
    </SafeAreaView>
  );
}

const estilos = StyleSheet.create({
  todo: { flex: 1, backgroundColor: COLOR.lomo },
  contenido: { padding: 20, gap: 24, flexGrow: 1 },
  claro: { color: COLOR.blanco },
  grande: { fontSize: 34, lineHeight: 40 },
  texto: { gap: 10 },
  tenue: { color: COLOR.lomoClaro, fontSize: 17, lineHeight: 25 },
  pie: { backgroundColor: COLOR.papel, padding: 20, gap: 12 },
});
