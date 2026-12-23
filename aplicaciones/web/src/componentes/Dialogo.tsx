import { useEffect, useId, useRef, type ReactNode } from 'react';

interface Propiedades { titulo: string; alCerrar: () => void; children: ReactNode }

/** Ventana modal nativa: el navegador encierra el foco y la cierra con Escape. */
export function Dialogo({ titulo, alCerrar, children }: Propiedades) {
  const ventana = useRef<HTMLDialogElement>(null);
  const id = useId();
  useEffect(() => {
    const actual = ventana.current;
    actual?.showModal();
    return () => actual?.close();
  }, []);
  return (
    <dialog ref={ventana} className="dialogo" aria-labelledby={id} onCancel={(e) => { e.preventDefault(); alCerrar(); }}>
      <h2 id={id}>{titulo}</h2>
      {children}
    </dialog>
  );
}

interface Confirmacion {
  titulo: string;
  children: ReactNode;
  accion: string;
  ocupado?: boolean;
  alConfirmar: () => void;
  alCerrar: () => void;
}

export function Confirmar({ titulo, children, accion, ocupado, alConfirmar, alCerrar }: Confirmacion) {
  return (
    <Dialogo titulo={titulo} alCerrar={alCerrar}>
      {children}
      <div className="acciones">
        <button type="button" className="boton boton-peligro" disabled={ocupado} onClick={alConfirmar}>{accion}</button>
        <button type="button" className="boton boton-claro" onClick={alCerrar}>Cancelar</button>
      </div>
    </Dialogo>
  );
}
