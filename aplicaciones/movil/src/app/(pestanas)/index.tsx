import MaterialCommunityIcons from '@expo/vector-icons/MaterialCommunityIcons';
import { useRouter } from 'expo-router';
import { useState } from 'react';
import { Pressable, StyleSheet, View } from 'react-native';
import {
  RECIENTES, useAlertas, useCuentas, useDatosTitular, useGastos, useRecomendaciones, useRectificar, useResponderRecomendacion,
  useSincronizar, useUltimoMes, useUltimosMovimientos,
} from '../../api/consultas';
import type { Cuenta, Recomendacion } from '../../api/tipos';
import { mensajeDe, useAvisar } from '../../componentes/avisos';
import { Acciones, Banco, Boton, Enlace, Hoja, Texto, Titulo } from '../../componentes/basicos';
import { Consulta } from '../../componentes/Consulta';
import { Gastos } from '../../componentes/Gastos';
import { Pantalla } from '../../componentes/Pantalla';
import { porRevisar, Renglon } from '../../componentes/Renglon';
import { useTitular } from '../../sesion/ProveedorSesion';
import { COLOR, LETRA } from '../../tema';
import { conSigno, dolares, fechaYHora, mesLargo, NOMBRE_BANCO, nombreCuenta, resumen, terminadaEn } from '../../textos';

export default function Libreta() {
  const cuentas = useCuentas();
  const vacia = cuentas.data?.cuentas.length === 0;
  return (
    <Pantalla cabecera={cuentas.data && !vacia && <Saldo total={cuentas.data.saldoConsolidado.monto} cuentas={cuentas.data.cuentas} />}>
      <Consulta consulta={cuentas} que="tu libreta">
        {() => (vacia ? <PrimerUso /> : (
          <>
            <ConfirmarCorreo />
            <Ultimos />
            <Ahorro />
            <GastosDelMes />
          </>
        ))}
      </Consulta>
    </Pantalla>
  );
}

function PrimerUso() {
  const router = useRouter();
  const nombre = useTitular().nombre.split(' ')[0];
  return (
    <Hoja>
      <Titulo nivel={1}>{nombre ? `${nombre}, tu` : 'Tu'} libreta está en blanco</Titulo>
      <Texto>Conecta tu primer banco para ver aquí su saldo y sus movimientos. Solo se consulta lo que tú autorices.</Texto>
      <Boton onPress={() => router.push('/conectar')}>Conectar un banco</Boton>
    </Hoja>
  );
}

function Saldo({ total, cuentas }: { total: number; cuentas: Cuenta[] }) {
  const sincronizar = useSincronizar();
  const avisar = useAvisar();
  const actualizar = () => sincronizar.mutate(undefined, {
    onSuccess: (s) => avisar(resumen(s), s.estado === 'COMPLETADA' ? 'bien' : 'error'),
    onError: (e) => avisar(mensajeDe(e), 'error'),
  });
  return (
    <View style={estilos.saldo}>
      <Texto style={estilos.saldoTexto}>Tienes en total</Texto>
      <Texto style={estilos.total}>{dolares(total)}</Texto>
      <SinRevisar />
      <Hoja style={estilos.cuentas}>
        {cuentas.map((c) => (
          <View key={c.id} style={estilos.cuenta}>
            <View style={estilos.crece}>
              <Banco id={c.bancoId} />
              <Texto>{nombreCuenta(c)} <Texto suave chico>{terminadaEn(c)}</Texto></Texto>
              {!c.esReciente && <Texto chico style={estilos.viejo}>El banco no responde. Saldo del {fechaYHora(c.saldoObtenidoEn)}.</Texto>}
            </View>
            <Texto fuerte style={estilos.cifra}>{dolares(c.saldo.monto)}</Texto>
          </View>
        ))}
        <Boton clase="claro" ocupado={sincronizar.isPending} onPress={actualizar}>
          {sincronizar.isPending ? 'Actualizando…' : 'Actualizar movimientos'}
        </Boton>
      </Hoja>
    </View>
  );
}

/** Lo urgente va junto al total: sin esto, un movimiento inusual solo se notaría en el número de la pestaña Alertas. */
function SinRevisar() {
  const router = useRouter();
  const nuevas = useAlertas().data?.filter((a) => !a.leida) ?? [];
  if (nuevas.length === 0) {
    return null;
  }
  const [ultima] = nuevas;
  const cuantas = nuevas.length === 1 ? 'Tienes 1 movimiento por revisar' : `Tienes ${nuevas.length} movimientos por revisar`;
  const cual = `${ultima.comercio ? `${ultima.comercio}, ` : ''}${dolares(ultima.importe.monto)} en el ${NOMBRE_BANCO[ultima.bancoId]}`;
  return (
    <Pressable accessibilityRole="button" accessibilityLabel={`${cuantas}. ${cual}. Revisar`} onPress={() => router.navigate('/alertas')}
      style={({ pressed }) => [estilos.sinRevisar, pressed && estilos.tenue]}>
      <View style={estilos.crece}>
        <Texto fuerte>{cuantas}</Texto>
        <Texto chico>{nuevas.length > 1 ? `El último: ${cual}` : cual}</Texto>
      </View>
      <Texto fuerte style={estilos.revisar}>Revisar</Texto>
    </Pressable>
  );
}

function Ultimos() {
  const router = useRouter();
  const movimientos = useUltimosMovimientos(RECIENTES);
  const alertas = porRevisar(useAlertas().data);
  return (
    <Hoja>
      <Titulo>Últimos movimientos</Titulo>
      <Consulta consulta={movimientos} que="los movimientos">
        {({ elementos }) => elementos.length
          ? <View>{elementos.map((m) => <Renglon key={m.id} movimiento={m} alerta={alertas.get(m.id)} />)}</View>
          : <Texto suave>Todavía no hay movimientos. Usa «Actualizar movimientos» para traerlos de tus bancos.</Texto>}
      </Consulta>
      <Enlace onPress={() => router.navigate('/movimientos')}>Ver todos</Enlace>
    </Hoja>
  );
}

function Ahorro() {
  const recomendaciones = useRecomendaciones();
  return (
    <Hoja>
      <Titulo>Dónde puedes ahorrar</Titulo>
      <Consulta consulta={recomendaciones} que="las recomendaciones">
        {(lista) => lista.length === 0
          ? <Texto suave>Todavía no hay recomendaciones. Aparecen cuando un banco autorizado para esto tiene movimientos.</Texto>
          : <View>{lista.map((r) => <UnaRecomendacion key={r.id} recomendacion={r} />)}</View>}
      </Consulta>
    </Hoja>
  );
}

/** Plegada muestra qué hacer y cuánto se ahorra; al tocarla se abre la explicación con las respuestas. */
function UnaRecomendacion({ recomendacion: r }: { recomendacion: Recomendacion }) {
  const [abierta, setAbierta] = useState(false);
  const responder = useResponderRecomendacion();
  const avisar = useAvisar();
  const titulo = conSigno(r.titulo);
  const ahorro = dolares(r.ahorroEstimadoMensual.monto);
  const contestar = (estado: 'ACEPTADA' | 'DESCARTADA') => responder.mutate({ id: r.id, estado }, {
    onSuccess: () => avisar(estado === 'ACEPTADA' ? 'Guardada entre las que vas a hacer.' : 'Descartada.'),
    onError: (e) => avisar(mensajeDe(e), 'error'),
  });
  return (
    <View style={estilos.recomendacion}>
      <Pressable accessibilityRole="button" accessibilityLabel={`${titulo}. Ahorras ${ahorro} al mes${r.estado === 'ACEPTADA' ? '. La vas a hacer' : ''}`} accessibilityState={{ expanded: abierta }}
        onPress={() => setAbierta(!abierta)} style={({ pressed }) => [estilos.plegada, pressed && estilos.tenue]}>
        <View style={estilos.crece}>
          <Titulo nivel={3}>{titulo}</Titulo>
          <View style={estilos.ahorro}>
            <Texto>Ahorras <Texto fuerte>{ahorro}</Texto> al mes</Texto>
            {r.estado === 'ACEPTADA' && <Texto fuerte style={estilos.bien}>La vas a hacer</Texto>}
          </View>
        </View>
        <MaterialCommunityIcons name={abierta ? 'chevron-up' : 'chevron-down'} size={26} color={COLOR.accion} />
      </Pressable>
      {abierta && (
        <View style={estilos.explicacion}>
          <Texto suave>{conSigno(r.descripcion)}</Texto>
          {r.estado !== 'ACEPTADA' && (
            <Acciones>
              <Boton clase="claro" ocupado={responder.isPending} etiqueta={`La voy a hacer: ${titulo}`} onPress={() => contestar('ACEPTADA')}>La voy a hacer</Boton>
              <Enlace ocupado={responder.isPending} etiqueta={`Descartar: ${titulo}`} onPress={() => contestar('DESCARTADA')}>Descartar</Enlace>
            </Acciones>
          )}
        </View>
      )}
    </View>
  );
}

function GastosDelMes() {
  const mes = useUltimoMes();
  const gastos = useGastos(mes);
  return (
    <Hoja>
      <Titulo>{mes ? `En qué gastaste en ${mesLargo(mes).split(' ')[0]}` : 'En qué gastaste'}</Titulo>
      <Consulta consulta={gastos} que="los gastos">
        {(g) => g.categorias.length ? <Gastos gastos={g} />
          : <Texto suave>No hay gastos en ese mes. Aquí solo entran los bancos que autorizaste para recomendarte cómo ahorrar.</Texto>}
      </Consulta>
    </Hoja>
  );
}

/** Los avisos por correo salen a la dirección que el titular confirma; no se copia sola desde el inicio de sesión. */
function ConfirmarCorreo() {
  const router = useRouter();
  const { nombre, correo } = useTitular();
  const datos = useDatosTitular();
  const rectificar = useRectificar();
  const avisar = useAvisar();
  if (!datos.data || datos.data.correo || !correo) {
    return null;
  }
  const confirmar = () => rectificar.mutate({ nombre: nombre || undefined, correo }, {
    onSuccess: () => avisar(`Los avisos llegarán a ${correo}.`),
    onError: (e) => avisar(mensajeDe(e), 'error'),
  });
  return (
    <Hoja style={estilos.franja}>
      <Texto>¿Enviamos los avisos de movimientos inusuales a <Texto fuerte>{correo}</Texto>?</Texto>
      <Acciones>
        <Boton ocupado={rectificar.isPending} onPress={confirmar}>Sí, a ese correo</Boton>
        <Enlace onPress={() => router.navigate('/mis-datos')}>Usar otro</Enlace>
      </Acciones>
    </Hoja>
  );
}

const estilos = StyleSheet.create({
  saldo: { backgroundColor: COLOR.lomo, paddingHorizontal: 14, paddingTop: 4, paddingBottom: 14 },
  saldoTexto: { color: COLOR.lomoClaro, paddingHorizontal: 4 },
  total: { color: COLOR.blanco, fontFamily: LETRA.titulo, fontSize: 42, lineHeight: 52, paddingHorizontal: 4, marginBottom: 12, fontVariant: ['lining-nums', 'tabular-nums'] },
  cuentas: { gap: 4 },
  cuenta: { flexDirection: 'row', alignItems: 'center', gap: 10, paddingVertical: 10, borderBottomWidth: 1, borderBottomColor: COLOR.renglon, marginBottom: 6 },
  crece: { flex: 1, gap: 2 },
  viejo: { color: COLOR.peligro },
  cifra: { fontVariant: ['tabular-nums'] },
  sinRevisar: { flexDirection: 'row', alignItems: 'center', gap: 12, minHeight: 60, marginBottom: 12, paddingVertical: 10, paddingHorizontal: 18, borderRadius: 3, backgroundColor: COLOR.resaltador },
  revisar: { textDecorationLine: 'underline' },
  tenue: { opacity: 0.6 },
  recomendacion: { borderTopWidth: 1, borderTopColor: COLOR.renglon },
  plegada: { flexDirection: 'row', alignItems: 'center', gap: 10, paddingVertical: 12 },
  ahorro: { flexDirection: 'row', flexWrap: 'wrap', columnGap: 14 },
  explicacion: { gap: 10, paddingBottom: 14 },
  bien: { color: COLOR.bien },
  franja: { backgroundColor: COLOR.consejo },
});
