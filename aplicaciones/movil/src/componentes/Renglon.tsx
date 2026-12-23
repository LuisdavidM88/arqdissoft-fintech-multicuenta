import { StyleSheet, View } from 'react-native';
import type { Alerta, Movimiento } from '../api/tipos';
import { COLOR } from '../tema';
import { concepto, fechaCorta, monto, senales } from '../textos';
import { Banco, Texto } from './basicos';

/** Alertas sin reconocer, por movimiento. */
export const porRevisar = (alertas: Alerta[] = []) =>
  new Map(alertas.filter((a) => !a.reconocida).map((a) => [a.movimientoId, a]));

const situacion = (a: Alerta) => `${a.leida ? 'Sin confirmar' : 'Por revisar'}: ${senales(a.motivo)[0]}`;

/** Un renglón de la libreta. Lo inusual que aún no se reconoce queda resaltado, como con marcador. */
export function Renglon({ movimiento: m, alerta }: { movimiento: Movimiento; alerta?: Alerta }) {
  const entra = m.tipo === 'CREDITO';
  return (
    <View accessible style={[estilos.renglon, alerta && estilos.resaltado]}
      accessibilityLabel={`${concepto(m)}, ${entra ? 'depósito' : 'retiro'} de ${monto(m.importe.monto)} dólares, ${fechaCorta(m.fecha)}${alerta ? `. ${situacion(alerta)}` : ''}`}>
      <Texto chico suave={!alerta} style={estilos.fecha}>{fechaCorta(m.fecha)}</Texto>
      <View style={estilos.medio}>
        <Texto>{concepto(m)}</Texto>
        {alerta && <Texto chico>{situacion(alerta)}</Texto>}
        <Banco id={m.bancoId} />
      </View>
      <Texto fuerte={entra} style={estilos.monto}>{entra ? '+' : ''}{monto(m.importe.monto)}</Texto>
    </View>
  );
}

const estilos = StyleSheet.create({
  renglon: { flexDirection: 'row', gap: 10, paddingVertical: 10, paddingHorizontal: 8, borderBottomWidth: 1, borderBottomColor: COLOR.renglon },
  resaltado: { backgroundColor: COLOR.resaltador },
  fecha: { width: 52, fontVariant: ['tabular-nums'] },
  medio: { flex: 1, gap: 2 },
  monto: { fontVariant: ['tabular-nums'], textAlign: 'right' },
});
