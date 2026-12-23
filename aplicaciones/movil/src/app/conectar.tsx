import { randomUUID } from 'expo-crypto';
import { useRouter } from 'expo-router';
import { useRef, useState } from 'react';
import { StyleSheet, View } from 'react-native';
import { conectarBanco, type Paso } from '../api/conectarBanco';
import { useRefrescarBancos } from '../api/consultas';
import type { BancoId, Finalidad } from '../api/tipos';
import { mensajeDe, useAvisar } from '../componentes/avisos';
import { Boton, Campo, Falla, Hoja, Opcion, Texto, Titulo } from '../componentes/basicos';
import { Pantalla } from '../componentes/Pantalla';
import { BANCOS, CUENTA_DE_PRUEBA, FINALIDADES, hoy, NOMBRE_BANCO, ORDEN_FINALIDADES, resumen, sumarMeses } from '../textos';

const PASOS: Record<Paso, string> = {
  permisos: 'Registrando tus permisos…', cuenta: 'Vinculando la cuenta…', movimientos: 'Trayendo los movimientos…',
};
const nuevasLlaves = () => Object.fromEntries([...ORDEN_FINALIDADES, 'vincular', 'sincronizar'].map((c) => [c, randomUUID()]));

export default function ConectarBanco() {
  const router = useRouter();
  const avisar = useAvisar();
  const refrescar = useRefrescarBancos();
  const [banco, setBanco] = useState<BancoId | null>(null);
  const [finalidades, setFinalidades] = useState<Finalidad[]>(['CONSOLIDAR_SALDOS']);
  const [meses, setMeses] = useState(12);
  const [numero, setNumero] = useState('');
  const [alias, setAlias] = useState('');
  const [autoriza, setAutoriza] = useState(false);
  const [paso, setPaso] = useState<Paso | null>(null);
  const [falla, setFalla] = useState('');
  // La llave cambia solo si cambian los datos: reintentar lo mismo no duplica nada
  const llaves = useRef<{ datos: string; valores: Record<string, string> }>({ datos: '', valores: {} });

  const alternar = (f: Finalidad) => setFinalidades((lista) => (lista.includes(f) ? lista.filter((x) => x !== f) : [...lista, f]));

  const enviar = async () => {
    if (!banco) return setFalla('Elige un banco.');
    if (!/^[0-9]{10,20}$/.test(numero.trim())) return setFalla('El número de cuenta tiene entre 10 y 20 números, sin espacios.');
    if (!autoriza) return setFalla('Marca la autorización para continuar.');
    const conexion = {
      bancoId: banco, finalidades: ORDEN_FINALIDADES.filter((f) => finalidades.includes(f)),
      vigenteHasta: sumarMeses(hoy(), meses), numeroCuenta: numero.trim(), alias: alias.trim(),
    };
    const huella = JSON.stringify(conexion);
    if (llaves.current.datos !== huella) {
      llaves.current = { datos: huella, valores: nuevasLlaves() };
    }
    setFalla('');
    try {
      const { sincronizacion } = await conectarBanco({ ...conexion, llaves: llaves.current.valores }, setPaso);
      avisar(`${NOMBRE_BANCO[banco]} conectado. ${resumen(sincronizacion)}`, sincronizacion.estado === 'COMPLETADA' ? 'bien' : 'error');
      router.dismissTo('/');
    } catch (error) {
      setFalla(`No se pudo conectar. ${mensajeDe(error)} Al intentar otra vez se continúa donde quedó.`);
      setPaso(null);
    } finally {
      refrescar();
    }
  };

  return (
    <Pantalla refrescable={false}>
      <Hoja>
        <Titulo>¿Qué banco?</Titulo>
        <View accessibilityRole="radiogroup" style={estilos.opciones}>
          {BANCOS.map((b) => <Opcion key={b} unica banco={b} nombre={NOMBRE_BANCO[b]} marcada={banco === b} alCambiar={() => setBanco(b)} />)}
        </View>
      </Hoja>
      <Hoja>
        <Titulo>¿Para qué podemos usar sus datos?</Titulo>
        {ORDEN_FINALIDADES.map((f) => {
          const necesaria = f === 'CONSOLIDAR_SALDOS';
          return (
            <Opcion key={f} nombre={FINALIDADES[f].nombre} marcada={finalidades.includes(f)} fija={necesaria} alCambiar={() => alternar(f)}
              explicacion={`${FINALIDADES[f].explicacion}${necesaria ? ' Hace falta para conectar la cuenta.' : ''}`} />
          );
        })}
        <Texto fuerte>Durante</Texto>
        <View accessibilityRole="radiogroup">
          {[3, 6, 12].map((m) => <Opcion key={m} unica nombre={`${m} meses`} marcada={meses === m} alCambiar={() => setMeses(m)} />)}
        </View>
      </Hoja>
      <Hoja>
        <Titulo>¿Qué cuenta?</Titulo>
        <Campo etiqueta="Número de cuenta" value={numero} onChangeText={setNumero} keyboardType="number-pad" maxLength={20} autoComplete="off"
          ayuda={`Se guarda cifrado y solo verás los últimos 4 números.${banco ? ` El ${NOMBRE_BANCO[banco]} es simulado; su cuenta de prueba es ${CUENTA_DE_PRUEBA[banco]}.` : ''}`} />
        <Campo etiqueta="Nombre para reconocerla (opcional)" value={alias} onChangeText={setAlias} maxLength={40} autoComplete="off" />
        <Opcion nombre="Autorizo a consultar mis datos de este banco solo para lo que marqué. Puedo retirar el permiso cuando quiera."
          suelta marcada={autoriza} alCambiar={() => setAutoriza(!autoriza)} />
        {falla !== '' && <Falla><Texto>{falla}</Texto></Falla>}
        <Boton ocupado={paso !== null} onPress={() => void enviar()}>{paso ? PASOS[paso] : 'Conectar banco'}</Boton>
      </Hoja>
    </Pantalla>
  );
}

const estilos = StyleSheet.create({
  opciones: { gap: 8 },
});
