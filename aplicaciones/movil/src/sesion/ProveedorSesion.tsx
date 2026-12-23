import { createContext, useContext, useEffect, useState, type ReactNode } from 'react';
import { observarSesion, recuperarSesion, type Sesion } from './sesion';

/** undefined mientras se lee el llavero del teléfono; null si no hay sesión. */
const Contexto = createContext<Sesion | null | undefined>(undefined);
export const useSesion = () => useContext(Contexto);

/** Solo para las pantallas que se muestran con la sesión iniciada. */
export function useTitular(): Sesion {
  const sesion = useSesion();
  return sesion ?? { id: '', nombre: '', correo: '', esCliente: false };
}

export function ProveedorSesion({ children }: { children: ReactNode }) {
  const [sesion, setSesion] = useState<Sesion | null | undefined>(undefined);
  useEffect(() => {
    observarSesion(setSesion);
    recuperarSesion().then(setSesion, () => setSesion(null));
  }, []);
  return <Contexto.Provider value={sesion}>{children}</Contexto.Provider>;
}
