import { useRouter } from 'expo-router';
import { useState } from 'react';
import { StyleSheet, View } from 'react-native';
import {
  useAlertas, useCuentas, useDatosTitular, useGastos, useRecomendaciones, useRectificar, useResponderRecomendacion,
  useSincronizar, useUltimosMovimientos,
} from '../../api/consultas';
import type { Cuenta } from '../../api/tipos';
import { mensajeDe, useAvisar } from '../../componentes/avisos';
import { Acciones, Banco, Boton, Enlace, Hoja, Texto, Titulo } from '../../componentes/basicos';
import { Consulta } from '../../componentes/Consulta';
import { Gastos } from '../../componentes/Gastos';
import { Pantalla } from '../../componentes/Pantalla';
import { porRevisar, Renglon } from '../../componentes/Renglon';
import { useTitular } from '../../sesion/ProveedorSesion';
import { COLOR, LETRA } from '../../tema';
import { dolares, fechaYHora, hoy, mesLargo, nombreCuenta, resumen, terminadaEn } from '../../textos';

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

function Ultimos() {
  const router = useRouter();
  const movimientos = useUltimosMovimientos(6);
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
  const responder = useResponderRecomendacion();
  const avisar = useAvisar();
  const contestar = (id: string, estado: 'ACEPTADA' | 'DESCARTADA') => responder.mutate({ id, estado }, {
    onSuccess: () => avisar(estado === 'ACEPTADA' ? 'Guardada entre las que vas a hacer.' : 'Descartada.'),
    onError: (e) => avisar(mensajeDe(e), 'error'),
  });
  return (
    <Hoja>
      <Titulo>Dónde puedes ahorrar</Titulo>
      <Consulta consulta={recomendaciones} que="las recomendaciones">
        {(lista) => lista.length === 0
          ? <Texto suave>Todavía no hay recomendaciones. Aparecen cuando un banco autorizado para esto tiene movimientos.</Texto>
          : lista.map((r) => (
            <View key={r.id} style={estilos.recomendacion}>
              <Titulo nivel={3}>{r.titulo}</Titulo>
              <Texto><Texto fuerte>{dolares(r.ahorroEstimadoMensual.monto)}</Texto> al mes</Texto>
              <Texto suave>{r.descripcion}</Texto>
              {r.estado === 'ACEPTADA' ? <Texto fuerte style={estilos.bien}>La vas a hacer</Texto> : (
                <Acciones>
                  <Boton clase="claro" ocupado={responder.isPending} etiqueta={`La voy a hacer: ${r.titulo}`} onPress={() => contestar(r.id, 'ACEPTADA')}>La voy a hacer</Boton>
                  <Enlace ocupado={responder.isPending} etiqueta={`Descartar: ${r.titulo}`} onPress={() => contestar(r.id, 'DESCARTADA')}>Descartar</Enlace>
                </Acciones>
              )}
            </View>
          ))}
      </Consulta>
    </Hoja>
  );
}

function GastosDelMes() {
  const [mes] = useState(() => hoy().slice(0, 7));
  const gastos = useGastos(mes);
  return (
    <Hoja>
      <Titulo>En qué gastaste en {mesLargo(mes).split(' ')[0]}</Titulo>
      <Consulta consulta={gastos} que="los gastos">
        {(g) => g.categorias.length ? <Gastos gastos={g} />
          : <Texto suave>No hay gastos este mes. Aquí solo entran los bancos que autorizaste para recomendarte cómo ahorrar.</Texto>}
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
  recomendacion: { gap: 6, paddingTop: 12, borderTopWidth: 1, borderTopColor: COLOR.renglon },
  bien: { color: COLOR.bien },
  franja: { backgroundColor: COLOR.consejo },
});
