import { useState } from 'react';
import { FlatList, Pressable, RefreshControl, StyleSheet, View } from 'react-native';
import { useAlertas, useMovimientos, type FiltroMovimientos } from '../../api/consultas';
import type { BancoId } from '../../api/tipos';
import { Cargando, Texto } from '../../componentes/basicos';
import { NoCargo } from '../../componentes/Consulta';
import { porRevisar, Renglon } from '../../componentes/Renglon';
import { COLOR } from '../../tema';
import { BANCOS, NOMBRE_BANCO } from '../../textos';

const FILTROS: { nombre: string; bancoId?: BancoId }[] = [
  { nombre: 'Todos' }, ...BANCOS.map((bancoId) => ({ nombre: NOMBRE_BANCO[bancoId], bancoId })),
];
const TIPOS: { nombre: string; tipo?: FiltroMovimientos['tipo'] }[] = [
  { nombre: 'Todo' }, { nombre: 'Retiros', tipo: 'DEBITO' }, { nombre: 'Depósitos', tipo: 'CREDITO' },
];

export default function Movimientos() {
  const [filtro, setFiltro] = useState<FiltroMovimientos>({});
  const movimientos = useMovimientos(filtro);
  const alertas = porRevisar(useAlertas().data);
  const lista = movimientos.data?.pages.flatMap((p) => p.elementos) ?? [];
  return (
    <View style={estilos.todo}>
      <View style={estilos.filtros}>
        <View accessibilityRole="radiogroup" accessibilityLabel="Banco" style={estilos.fila}>
          {FILTROS.map((f) => <Filtro key={f.nombre} nombre={f.nombre} activo={filtro.bancoId === f.bancoId} elegir={() => setFiltro({ ...filtro, bancoId: f.bancoId })} />)}
        </View>
        <View accessibilityRole="radiogroup" accessibilityLabel="Tipo" style={estilos.fila}>
          {TIPOS.map((t) => <Filtro key={t.nombre} nombre={t.nombre} activo={filtro.tipo === t.tipo} elegir={() => setFiltro({ ...filtro, tipo: t.tipo })} />)}
        </View>
      </View>
      <FlatList
        data={lista}
        keyExtractor={(m) => m.id}
        renderItem={({ item }) => <Renglon movimiento={item} alerta={alertas.get(item.id)} />}
        style={estilos.lista}
        contentContainerStyle={estilos.contenido}
        onEndReached={() => { if (movimientos.hasNextPage && !movimientos.isFetchingNextPage) void movimientos.fetchNextPage(); }}
        refreshControl={<RefreshControl refreshing={movimientos.isRefetching && !movimientos.isFetchingNextPage} onRefresh={() => void movimientos.refetch()} tintColor={COLOR.accion} />}
        ListEmptyComponent={movimientos.data
          ? <Texto suave style={estilos.vacia}>No hay movimientos con estos filtros.</Texto>
          : movimientos.failureCount > 0
            ? <NoCargo que="los movimientos" error={movimientos.failureReason} repetir={() => void movimientos.refetch()} />
            : <Cargando que="los movimientos" />}
        ListFooterComponent={movimientos.isFetchingNextPage ? <Cargando que="más movimientos" /> : undefined}
      />
    </View>
  );
}

function Filtro({ nombre, activo, elegir }: { nombre: string; activo: boolean; elegir: () => void }) {
  return (
    <Pressable accessibilityRole="radio" accessibilityState={{ checked: activo }} onPress={elegir} hitSlop={4}
      style={[estilos.filtro, activo && estilos.filtroActivo]}>
      <Texto chico fuerte={activo} style={activo && estilos.filtroTexto}>{nombre}</Texto>
    </Pressable>
  );
}

const estilos = StyleSheet.create({
  todo: { flex: 1 },
  filtros: { padding: 14, gap: 10 },
  fila: { flexDirection: 'row', flexWrap: 'wrap', gap: 8 },
  filtro: { minHeight: 38, justifyContent: 'center', paddingHorizontal: 12, borderWidth: 1, borderColor: COLOR.borde, borderRadius: 4, backgroundColor: COLOR.hoja },
  filtroActivo: { backgroundColor: COLOR.accion, borderColor: COLOR.accion },
  filtroTexto: { color: COLOR.blanco },
  lista: { flex: 1, backgroundColor: COLOR.hoja },
  contenido: { paddingHorizontal: 10, paddingBottom: 24 },
  vacia: { padding: 16 },
});
