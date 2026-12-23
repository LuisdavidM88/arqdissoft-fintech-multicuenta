import { createContext, useContext } from 'react';

export type Avisar = (mensaje: string, tipo?: 'bien' | 'error') => void;
export const ContextoAvisos = createContext<Avisar>(() => {});
export const useAvisar = () => useContext(ContextoAvisos);

export const mensajeDe = (error: unknown) =>
  error instanceof Error ? error.message : 'No se pudo completar la operación.';
