import { useCallback, useRef, useState, type ReactNode } from 'react';
import { AccessibilityInfo, Pressable, StyleSheet, View } from 'react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import { COLOR } from '../tema';
import { ContextoAvisos, type Avisar } from './avisos';
import { Texto } from './basicos';

/** Mensaje breve sobre el título de la pantalla, donde no tapa ningún botón del contenido. El lector de pantalla también lo dice; se cierra al tocarlo. */
export function Avisos({ children }: { children: ReactNode }) {
  const [aviso, setAviso] = useState<{ mensaje: string; tipo: 'bien' | 'error' } | null>(null);
  const reloj = useRef<ReturnType<typeof setTimeout>>(undefined);
  const { top } = useSafeAreaInsets();
  const avisar = useCallback<Avisar>((mensaje, tipo = 'bien') => {
    clearTimeout(reloj.current);
    setAviso({ mensaje, tipo });
    AccessibilityInfo.announceForAccessibility(mensaje);
    reloj.current = setTimeout(() => setAviso(null), tipo === 'error' ? 9000 : 5000);
  }, []);
  return (
    <ContextoAvisos.Provider value={avisar}>
      {children}
      {aviso && (
        <View pointerEvents="box-none" style={[estilos.lugar, { top }]}>
          <Pressable accessibilityHint="Toca para cerrar" onPress={() => setAviso(null)} style={[estilos.aviso, aviso.tipo === 'error' && estilos.error]}>
            <Texto style={aviso.tipo === 'error' && estilos.textoError}>{aviso.mensaje}</Texto>
          </Pressable>
        </View>
      )}
    </ContextoAvisos.Provider>
  );
}

const estilos = StyleSheet.create({
  lugar: { position: 'absolute', left: 10, right: 10 },
  aviso: { minHeight: 44, justifyContent: 'center', backgroundColor: COLOR.consejo, borderRadius: 4, paddingVertical: 10, paddingHorizontal: 14 },
  error: { backgroundColor: COLOR.peligro },
  textoError: { color: COLOR.blanco },
});
