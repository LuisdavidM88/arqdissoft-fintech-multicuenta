import type { UseQueryResult } from '@tanstack/react-query';
import type { ReactNode } from 'react';
import { Boton, Cargando, Falla, Texto } from './basicos';
import { mensajeDe } from './avisos';

interface Propiedades<T> { consulta: UseQueryResult<T>; que: string; children: (datos: T) => ReactNode }

/** Muestra los datos, la carga o el error de una consulta. Si una parte falla, las demás siguen en pantalla. */
export function Consulta<T>({ consulta, que, children }: Propiedades<T>) {
  if (consulta.data !== undefined) {
    return <>{children(consulta.data)}</>;
  }
  // Se avisa desde el primer intento fallido, aunque por detrás se siga intentando
  if (consulta.failureCount > 0) {
    return <NoCargo que={que} error={consulta.failureReason} repetir={() => void consulta.refetch()} />;
  }
  return <Cargando que={que} />;
}

export function NoCargo({ que, error, repetir }: { que: string; error: unknown; repetir: () => void }) {
  return (
    <Falla>
      <Texto><Texto fuerte>Hubo un problema al cargar {que}.</Texto> {mensajeDe(error)}</Texto>
      <Boton clase="claro" onPress={repetir}>Intentar otra vez</Boton>
    </Falla>
  );
}
