import { useState, type ReactNode } from 'react';
import { KeyboardAvoidingView, Platform, RefreshControl, ScrollView, StyleSheet, View } from 'react-native';
import { useQueryClient } from '@tanstack/react-query';
import { COLOR } from '../tema';

/** Contenido con desplazamiento; al deslizar hacia abajo vuelve a pedir lo que se ve en pantalla. */
export function Pantalla({ children, cabecera, refrescable = true }: { children: ReactNode; cabecera?: ReactNode; refrescable?: boolean }) {
  const consultas = useQueryClient();
  const [refrescando, setRefrescando] = useState(false);
  const refrescar = () => {
    setRefrescando(true);
    void consultas.refetchQueries({ type: 'active', predicate: (c) => c.queryKey[0] !== 'titular' }).finally(() => setRefrescando(false));
  };
  return (
    <KeyboardAvoidingView style={estilos.todo} behavior={Platform.OS === 'ios' ? 'padding' : undefined}>
      <ScrollView keyboardShouldPersistTaps="handled" contentContainerStyle={estilos.contenido}
        refreshControl={refrescable ? <RefreshControl refreshing={refrescando} onRefresh={refrescar} tintColor={COLOR.accion} /> : undefined}>
        {cabecera}
        <View style={estilos.partes}>{children}</View>
      </ScrollView>
    </KeyboardAvoidingView>
  );
}

const estilos = StyleSheet.create({
  todo: { flex: 1, backgroundColor: COLOR.papel },
  contenido: { paddingBottom: 32 },
  partes: { padding: 14, gap: 14 },
});
