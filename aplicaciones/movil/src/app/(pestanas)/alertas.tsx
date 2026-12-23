import { useRouter } from 'expo-router';
import { useState } from 'react';
import { StyleSheet, Switch, View } from 'react-native';
import { useAlertas, useBorrarRegla, useCambiarAlerta, useGuardarRegla, useReglas, useUltimosMovimientos } from '../../api/consultas';
import type { Alerta, Regla, ReglaCrear } from '../../api/tipos';
import { useAvisosTelefono } from '../../avisos/useAvisosTelefono';
import { mensajeDe, useAvisar } from '../../componentes/avisos';
import { Acciones, Banco, Boton, Enlace, Hoja, Texto, Titulo } from '../../componentes/basicos';
import { Consulta } from '../../componentes/Consulta';
import { Pantalla } from '../../componentes/Pantalla';
import { COLOR } from '../../tema';
import { canalesDe, concepto, describirRegla, dolares, fechaYHora, senales } from '../../textos';

export default function Alertas() {
  const alertas = useAlertas();
  // Algunos bancos no informan el comercio: se usa la descripción del movimiento
  const { data: recientes } = useUltimosMovimientos(100);
  const nombre = (a: Alerta) => {
    const movimiento = recientes?.elementos.find((m) => m.id === a.movimientoId);
    return a.comercio || (movimiento && concepto(movimiento)) || 'Movimiento sin nombre';
  };
  return (
    <Pantalla>
      <AvisosTelefono />
      <Consulta consulta={alertas} que="las alertas">
        {(lista) => lista.length === 0
          ? <Hoja><Texto suave>No hay nada por revisar. Solo se vigilan los bancos que autorizaste para avisarte de movimientos inusuales.</Texto></Hoja>
          : lista.map((a) => <UnaAlerta key={a.id} alerta={a} nombre={nombre(a)} />)}
      </Consulta>
      <Reglas />
    </Pantalla>
  );
}

/** El permiso se pide cuando el titular lo toca, con la explicación a la vista, y no al abrir la aplicación. */
function AvisosTelefono() {
  const { activos, activar } = useAvisosTelefono();
  const avisar = useAvisar();
  if (activos) {
    return null;
  }
  return (
    <Hoja style={estilos.franja}>
      <Texto>Recibe en este teléfono un aviso cuando aparezca un movimiento inusual.</Texto>
      <Boton ocupado={activar.isPending} onPress={() => activar.mutate(undefined, {
        onSuccess: (registro) => registro
          ? avisar('Avisos activados en este teléfono.')
          : avisar('No diste permiso. Puedes cambiarlo en los ajustes del teléfono.', 'error'),
        onError: (e) => avisar(mensajeDe(e), 'error'),
      })}>Activar avisos</Boton>
    </Hoja>
  );
}

function UnaAlerta({ alerta, nombre }: { alerta: Alerta; nombre: string }) {
  const cambiar = useCambiarAlerta();
  const avisar = useAvisar();
  const [noEsMio, setNoEsMio] = useState(false);
  const enviar = (cambio: { leida?: boolean; reconocida?: boolean }, mensaje?: string) => cambiar.mutate({ id: alerta.id, ...cambio }, {
    onSuccess: () => mensaje && avisar(mensaje),
    onError: (e) => avisar(mensajeDe(e), 'error'),
  });
  const esMio = () => enviar({ leida: true, reconocida: true }, 'Listo, no volveremos a marcar ese comercio como nuevo.');
  return (
    <Hoja>
      <View style={estilos.cabeza}>
        <Titulo style={estilos.crece}>{nombre}</Titulo>
        <Titulo style={!alerta.reconocida && estilos.resaltado}>{dolares(alerta.importe.monto)}</Titulo>
      </View>
      <View style={estilos.donde}>
        <Banco id={alerta.bancoId} />
        <Texto chico suave>{fechaYHora(alerta.fechaMovimiento)}</Texto>
        {!alerta.leida && <Texto chico fuerte style={estilos.nueva}>Nueva</Texto>}
      </View>
      <View>{senales(alerta.motivo).map((s, i) => <Texto key={s} suave={i > 0}>{s}</Texto>)}</View>
      {alerta.reconocida && <Texto fuerte style={estilos.bien}>Confirmaste que es tuyo</Texto>}
      {!alerta.reconocida && !noEsMio && (
        <>
          {/* El servicio guarda si la alerta se leyó y si se reconoció: leída y sin reconocer es todo lo que se puede afirmar */}
          {alerta.leida && <Texto fuerte>La viste, pero no confirmaste que sea tuyo</Texto>}
          <Acciones>
            <Boton ocupado={cambiar.isPending} onPress={esMio}>Es mío</Boton>
            <Boton clase="claro" onPress={() => { setNoEsMio(true); if (!alerta.leida) enviar({ leida: true }); }}>No lo reconozco</Boton>
          </Acciones>
        </>
      )}
      {!alerta.reconocida && noEsMio && (
        <View accessibilityLiveRegion="polite" style={estilos.consejo}>
          <Texto fuerte style={estilos.noEsMio}>Marcaste que no lo reconoces</Texto>
          <Texto>Llama ahora a tu banco con el número que aparece en tu tarjeta y pide bloquear la cuenta. Desde aquí solo se consultan tus datos: no se pueden hacer ni detener pagos.</Texto>
          <Enlace ocupado={cambiar.isPending} onPress={esMio}>Me equivoqué, sí es mío</Enlace>
        </View>
      )}
    </Hoja>
  );
}

function Reglas() {
  const router = useRouter();
  const reglas = useReglas();
  return (
    <Hoja>
      <Titulo>Tus reglas</Titulo>
      <Texto suave>Siempre te avisamos de los gastos muy por encima de lo habitual. Aquí agregas lo que además te importa.</Texto>
      <Consulta consulta={reglas} que="las reglas">{(lista) => lista.map((r) => <UnaRegla key={r.id} regla={r} />)}</Consulta>
      <Boton clase="claro" onPress={() => router.push('/regla')}>Agregar regla</Boton>
    </Hoja>
  );
}

const aCuerpo = (r: Regla, activa: boolean) => ({
  tipo: r.tipo, canales: r.canales, activa,
  ...(r.tipo === 'MONTO_MAXIMO' && { montoMaximo: r.montoMaximo }),
  ...(r.tipo === 'HORARIO' && { horaDesde: r.horaDesde?.slice(0, 5), horaHasta: r.horaHasta?.slice(0, 5) }),
}) as ReglaCrear;

function UnaRegla({ regla }: { regla: Regla }) {
  const guardar = useGuardarRegla();
  const borrar = useBorrarRegla();
  const avisar = useAvisar();
  const alFallar = (e: unknown) => avisar(mensajeDe(e), 'error');
  // Responde al toque; si el servidor no lo acepta, vuelve a su sitio
  const activa = guardar.isPending ? Boolean(guardar.variables.regla.activa) : regla.activa;
  return (
    <View style={estilos.regla}>
      <View style={estilos.crece}>
        <Texto fuerte>{describirRegla(regla)}</Texto>
        <Texto chico suave>Por {canalesDe(regla)}</Texto>
      </View>
      <Switch accessibilityLabel={describirRegla(regla)} value={activa} disabled={guardar.isPending} trackColor={{ true: COLOR.accion }} style={estilos.interruptor}
        onValueChange={(si) => guardar.mutate({ id: regla.id, regla: aCuerpo(regla, si) }, { onError: alFallar })} />
      <Enlace etiqueta={`Borrar la regla: ${describirRegla(regla)}`} ocupado={borrar.isPending}
        onPress={() => borrar.mutate(regla.id, { onSuccess: () => avisar('Regla borrada.'), onError: alFallar })}>Borrar</Enlace>
    </View>
  );
}

const estilos = StyleSheet.create({
  franja: { backgroundColor: COLOR.consejo },
  cabeza: { flexDirection: 'row', alignItems: 'flex-start', gap: 12 },
  crece: { flex: 1 },
  resaltado: { backgroundColor: COLOR.resaltador, paddingHorizontal: 6 },
  donde: { flexDirection: 'row', flexWrap: 'wrap', alignItems: 'center', columnGap: 14 },
  nueva: { color: COLOR.accion },
  bien: { color: COLOR.bien },
  consejo: { backgroundColor: COLOR.consejo, padding: 14, gap: 6 },
  noEsMio: { color: COLOR.peligro },
  // En iOS el interruptor se pega arriba de su fila si no se le indica otra cosa
  interruptor: { alignSelf: 'center' },
  regla: { flexDirection: 'row', alignItems: 'center', gap: 12, borderTopWidth: 1, borderTopColor: COLOR.renglon, paddingTop: 10 },
});
