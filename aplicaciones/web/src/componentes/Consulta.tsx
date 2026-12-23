import type { UseQueryResult } from '@tanstack/react-query';
import type { ReactNode } from 'react';
import { mensajeDe } from './avisos';

interface Propiedades<T> { consulta: UseQueryResult<T>; que: string; children: (datos: T) => ReactNode }

/** Muestra los datos, la carga o el error de una consulta. Si una parte falla, las demás siguen en pantalla. */
export function Consulta<T>({ consulta, que, children }: Propiedades<T>) {
  if (consulta.data !== undefined) {
    return <>{children(consulta.data)}</>;
  }
  // Se avisa desde el primer intento fallido, aunque por detrás se siga intentando
  if (consulta.failureCount > 0) {
    return (
      <div className="falla" role="alert">
        <p><strong>Hubo un problema al cargar {que}.</strong> {mensajeDe(consulta.failureReason)}</p>
        <button type="button" className="boton boton-claro" onClick={() => void consulta.refetch()}>Intentar otra vez</button>
      </div>
    );
  }
  return <p className="cargando" role="status">Cargando {que}…</p>;
}
