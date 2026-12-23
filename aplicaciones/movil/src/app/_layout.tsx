import { AtkinsonHyperlegibleNext_400Regular, AtkinsonHyperlegibleNext_700Bold } from '@expo-google-fonts/atkinson-hyperlegible-next';
import { ZillaSlab_600SemiBold } from '@expo-google-fonts/zilla-slab';
import { focusManager, QueryClientProvider } from '@tanstack/react-query';
import { useFonts } from 'expo-font';
import { Stack } from 'expo-router';
import * as SplashScreen from 'expo-splash-screen';
import { StatusBar } from 'expo-status-bar';
import * as WebBrowser from 'expo-web-browser';
import { useEffect, useState } from 'react';
import { AppState } from 'react-native';
import { SafeAreaProvider } from 'react-native-safe-area-context';
import { crearClienteConsultas } from '../api/consultas';
import { Avisos } from '../componentes/Avisos';
import { ProveedorSesion, useSesion } from '../sesion/ProveedorSesion';
import { COLOR, LETRA } from '../tema';

WebBrowser.maybeCompleteAuthSession();
void SplashScreen.preventAutoHideAsync();

export default function Raiz() {
  const [consultas] = useState(crearClienteConsultas);
  // Al volver a la aplicación se actualiza lo que está en pantalla
  useEffect(() => {
    const cambio = AppState.addEventListener('change', (estado) => focusManager.setFocused(estado === 'active'));
    return () => cambio.remove();
  }, []);
  return (
    <SafeAreaProvider>
      <QueryClientProvider client={consultas}>
        <ProveedorSesion>
          <Avisos>
            <StatusBar style="light" />
            <Paginas alCerrar={() => consultas.clear()} />
          </Avisos>
        </ProveedorSesion>
      </QueryClientProvider>
    </SafeAreaProvider>
  );
}

function Paginas({ alCerrar }: { alCerrar: () => void }) {
  const sesion = useSesion();
  const [letras, fallaLetras] = useFonts({ AtkinsonHyperlegibleNext_400Regular, AtkinsonHyperlegibleNext_700Bold, ZillaSlab_600SemiBold });
  const lista = (letras || fallaLetras !== null) && sesion !== undefined;
  useEffect(() => {
    if (lista) void SplashScreen.hideAsync();
  }, [lista]);
  useEffect(() => {
    if (sesion === null) alCerrar();   // Los datos de un titular no quedan en memoria para el siguiente
  }, [sesion, alCerrar]);
  if (!lista) {
    return null;
  }
  return (
    <Stack screenOptions={{
      headerStyle: { backgroundColor: COLOR.lomo }, headerTintColor: COLOR.blanco, headerTitleStyle: { fontFamily: LETRA.titulo, fontSize: 20 },
      headerBackButtonDisplayMode: 'minimal', contentStyle: { backgroundColor: COLOR.papel },
    }}>
      <Stack.Protected guard={sesion !== null}>
        <Stack.Screen name="(pestanas)" options={{ headerShown: false }} />
        <Stack.Screen name="conectar" options={{ title: 'Conectar un banco' }} />
        <Stack.Screen name="regla" options={{ title: 'Agregar regla' }} />
        <Stack.Screen name="solicitud" options={{ title: 'Nueva solicitud' }} />
        <Stack.Screen name="sesion" options={{ headerShown: false }} />
      </Stack.Protected>
      <Stack.Protected guard={sesion === null}>
        <Stack.Screen name="entrada" options={{ headerShown: false }} />
      </Stack.Protected>
    </Stack>
  );
}
