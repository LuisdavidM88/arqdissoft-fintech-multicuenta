import { useCallback, useRef, useState, type ReactNode } from 'react';
import { ContextoAvisos, type Avisar } from './avisos';

interface Aviso { id: number; mensaje: string; tipo: 'bien' | 'error' }

export function Avisos({ children }: { children: ReactNode }) {
  const [avisos, setAvisos] = useState<Aviso[]>([]);
  const siguiente = useRef(1);
  const quitar = useCallback((id: number) => setAvisos((lista) => lista.filter((a) => a.id !== id)), []);
  const avisar = useCallback<Avisar>((mensaje, tipo = 'bien') => {
    const id = siguiente.current++;
    setAvisos((lista) => [...lista.slice(-2), { id, mensaje, tipo }]);
    window.setTimeout(() => quitar(id), tipo === 'error' ? 9000 : 5000);
  }, [quitar]);
  return (
    <ContextoAvisos.Provider value={avisar}>
      {children}
      <div className="avisos" role="status" aria-live="polite">
        {avisos.map((a) => (
          <div key={a.id} className={`aviso aviso-${a.tipo}`}>
            <span>{a.mensaje}</span>
            <button type="button" className="aviso-cerrar" aria-label="Cerrar aviso" onClick={() => quitar(a.id)}>×</button>
          </div>
        ))}
      </div>
    </ContextoAvisos.Provider>
  );
}
