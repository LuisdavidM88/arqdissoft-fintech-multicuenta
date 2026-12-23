import MaterialCommunityIcons from '@expo/vector-icons/MaterialCommunityIcons';
import { Tabs } from 'expo-router';
import type { ComponentProps } from 'react';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import { useAlertas } from '../../api/consultas';
import { useMostrarNuevas } from '../../avisos/useAvisosTelefono';
import { SoloTitulares } from '../../componentes/SoloTitulares';
import { useTitular } from '../../sesion/ProveedorSesion';
import { COLOR, LETRA } from '../../tema';

type Icono = ComponentProps<typeof MaterialCommunityIcons>['name'];
const PESTANAS: { name: string; title: string; icono: Icono }[] = [
  { name: 'index', title: 'Libreta', icono: 'notebook-outline' },
  { name: 'movimientos', title: 'Movimientos', icono: 'format-list-bulleted' },
  { name: 'alertas', title: 'Alertas', icono: 'bell-outline' },
  { name: 'bancos', title: 'Bancos', icono: 'bank-outline' },
  { name: 'mis-datos', title: 'Mis datos', icono: 'account-outline' },
];

export default function Pestanas() {
  return useTitular().esCliente ? <PestanasTitular /> : <SoloTitulares />;
}

function PestanasTitular() {
  const { data: alertas } = useAlertas();
  const { bottom } = useSafeAreaInsets();
  useMostrarNuevas();
  const nuevas = alertas?.filter((a) => !a.leida).length ?? 0;
  return (
    <Tabs screenOptions={{
      headerStyle: { backgroundColor: COLOR.lomo }, headerTintColor: COLOR.blanco, headerShadowVisible: false,
      headerTitleStyle: { fontFamily: LETRA.titulo, fontSize: 22 }, headerTitleAlign: 'left',
      tabBarActiveTintColor: COLOR.accion, tabBarInactiveTintColor: COLOR.suave,
      tabBarStyle: { height: 58 + bottom },
      tabBarLabelStyle: { fontFamily: LETRA.fuerte, fontSize: 11, lineHeight: 14 }, sceneStyle: { backgroundColor: COLOR.papel },
    }}>
      {PESTANAS.map(({ name, title, icono }) => (
        <Tabs.Screen key={name} name={name} options={{
          title,
          tabBarIcon: ({ color, size }) => <MaterialCommunityIcons name={icono} color={color as string} size={size} />,
          ...(name === 'alertas' && nuevas > 0 && {
            tabBarBadge: nuevas, tabBarBadgeStyle: { backgroundColor: COLOR.resaltador, color: COLOR.tinta },
            tabBarAccessibilityLabel: `Alertas, ${nuevas} sin leer`,
          }),
        }} />
      ))}
    </Tabs>
  );
}
