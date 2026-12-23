import { Redirect } from 'expo-router';

/** Android abre también esta ruta al volver del inicio de sesión; la sesión ya la recibió sesion.ts. */
export default function Sesion() {
  return <Redirect href="/" />;
}
