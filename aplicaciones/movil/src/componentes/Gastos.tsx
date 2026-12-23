import { useState } from 'react';
import { StyleSheet, View } from 'react-native';
import type { GastosMes } from '../api/tipos';
import { COLOR } from '../tema';
import { CATEGORIAS, dolares } from '../textos';
import { Enlace, Texto } from './basicos';

const VISIBLES = 5;

/** Barras de mayor a menor, en un solo color: lo que importa es comparar tamaños. */
export function Gastos({ gastos }: { gastos: GastosMes }) {
  const [todas, setTodas] = useState(false);
  const ordenadas = [...gastos.categorias].sort((a, b) => b.total.monto - a.total.monto);
  const mayor = ordenadas[0]?.total.monto ?? 1;
  return (
    <>
      <Texto><Texto fuerte>{dolares(gastos.total.monto)}</Texto> en total</Texto>
      {(todas ? ordenadas : ordenadas.slice(0, VISIBLES)).map((c) => (
        <View key={c.categoria} accessible accessibilityLabel={`${CATEGORIAS[c.categoria] ?? c.categoria}: ${dolares(c.total.monto)}, ${Math.round(c.porcentaje)} por ciento`}>
          <View style={estilos.fila}>
            <Texto>{CATEGORIAS[c.categoria] ?? c.categoria}</Texto>
            <Texto style={estilos.cifra}>{dolares(c.total.monto)}</Texto>
          </View>
          <View style={[estilos.barra, { width: `${Math.max(1, (c.total.monto / mayor) * 100)}%` }]} />
        </View>
      ))}
      {ordenadas.length > VISIBLES && (
        <Enlace onPress={() => setTodas(!todas)}>{todas ? 'Ver solo las principales' : `Ver las ${ordenadas.length} categorías`}</Enlace>
      )}
    </>
  );
}

const estilos = StyleSheet.create({
  fila: { flexDirection: 'row', justifyContent: 'space-between' },
  cifra: { fontVariant: ['tabular-nums'] },
  barra: { height: 10, borderTopRightRadius: 4, borderBottomRightRadius: 4, backgroundColor: COLOR.accion, marginTop: 2 },
});
