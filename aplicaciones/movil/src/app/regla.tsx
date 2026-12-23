import { useRouter } from 'expo-router';
import { useState } from 'react';
import { StyleSheet, View } from 'react-native';
import { useGuardarRegla } from '../api/consultas';
import type { ReglaCrear, TipoRegla } from '../api/tipos';
import { mensajeDe, useAvisar } from '../componentes/avisos';
import { Boton, Campo, Falla, Hoja, Opcion, Texto, Titulo } from '../componentes/basicos';
import { Pantalla } from '../componentes/Pantalla';
import { REGLAS } from '../textos';

const HORA = /^([01][0-9]|2[0-3]):[0-5][0-9]$/;

export default function NuevaRegla() {
  const router = useRouter();
  const guardar = useGuardarRegla();
  const avisar = useAvisar();
  const [tipo, setTipo] = useState<TipoRegla>('MONTO_MAXIMO');
  const [monto, setMonto] = useState('200');
  const [desde, setDesde] = useState('23:00');
  const [hasta, setHasta] = useState('06:00');
  const [push, setPush] = useState(true);
  const [correo, setCorreo] = useState(true);
  const [falla, setFalla] = useState('');

  const enviar = () => {
    const valor = Number(monto.replace(',', '.'));
    if (tipo === 'MONTO_MAXIMO' && !(valor > 0)) return setFalla('Escribe un monto mayor que cero.');
    if (tipo === 'HORARIO' && !(HORA.test(desde) && HORA.test(hasta))) return setFalla('Escribe las horas así: 23:00.');
    if (!push && !correo) return setFalla('Elige al menos una forma de avisarte.');
    const regla = {
      tipo, activa: true, canales: [push && 'push', correo && 'correo'].filter(Boolean),
      ...(tipo === 'MONTO_MAXIMO' && { montoMaximo: valor }),
      ...(tipo === 'HORARIO' && { horaDesde: desde, horaHasta: hasta }),
    } as ReglaCrear;
    guardar.mutate({ regla }, {
      onSuccess: () => { avisar('Regla agregada.'); router.back(); },
      onError: (error) => setFalla(mensajeDe(error)),
    });
  };

  return (
    <Pantalla refrescable={false}>
      <Hoja>
        <Titulo>¿Qué quieres vigilar?</Titulo>
        <View accessibilityRole="radiogroup">
          {(Object.keys(REGLAS) as TipoRegla[]).map((t) => (
            <Opcion key={t} unica nombre={REGLAS[t].nombre} explicacion={REGLAS[t].explicacion} marcada={tipo === t} alCambiar={() => setTipo(t)} />
          ))}
        </View>
        {tipo === 'MONTO_MAXIMO' && <Campo etiqueta="Avisar desde este monto, en dólares" value={monto} onChangeText={setMonto} keyboardType="decimal-pad" />}
        {tipo === 'HORARIO' && (
          <View style={estilos.fila}>
            <View style={estilos.mitad}><Campo etiqueta="Desde" value={desde} onChangeText={setDesde} maxLength={5} keyboardType="numbers-and-punctuation" /></View>
            <View style={estilos.mitad}><Campo etiqueta="Hasta" value={hasta} onChangeText={setHasta} maxLength={5} keyboardType="numbers-and-punctuation" /></View>
          </View>
        )}
      </Hoja>
      <Hoja>
        <Titulo>¿Cómo te avisamos?</Titulo>
        <Opcion nombre="Notificación en el teléfono" marcada={push} alCambiar={() => setPush(!push)} />
        <Opcion nombre="Por correo" marcada={correo} alCambiar={() => setCorreo(!correo)} />
        {falla !== '' && <Falla><Texto>{falla}</Texto></Falla>}
        <Boton ocupado={guardar.isPending} onPress={enviar}>Agregar regla</Boton>
      </Hoja>
    </Pantalla>
  );
}

const estilos = StyleSheet.create({ fila: { flexDirection: 'row', gap: 14 }, mitad: { flex: 1 } });
