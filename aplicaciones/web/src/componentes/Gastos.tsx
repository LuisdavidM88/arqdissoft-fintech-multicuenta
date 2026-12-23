import { useState } from 'react';
import type { GastosMes } from '../api/tipos';
import { CATEGORIAS, dolares } from '../textos';

const VISIBLES = 6;

/** Barras horizontales de mayor a menor, en un solo color: lo que importa es comparar tamaños. */
export function Gastos({ gastos }: { gastos: GastosMes }) {
  const [todas, setTodas] = useState(false);
  const [activa, setActiva] = useState<string | null>(null);
  const ordenadas = [...gastos.categorias].sort((a, b) => b.total.monto - a.total.monto);
  const lista = todas ? ordenadas : ordenadas.slice(0, VISIBLES);
  const mayor = ordenadas[0]?.total.monto ?? 1;
  return (
    <>
      <p><strong>{dolares(gastos.total.monto)}</strong> en total</p>
      <ul className="barras">
        {lista.map((c) => (
          <li
            key={c.categoria}
            tabIndex={0}
            onMouseEnter={() => setActiva(c.categoria)}
            onMouseLeave={() => setActiva(null)}
            onFocus={() => setActiva(c.categoria)}
            onBlur={() => setActiva(null)}
          >
            <span className="barra-nombre">{CATEGORIAS[c.categoria] ?? c.categoria}</span>
            <span className="barra-pista" aria-hidden="true">
              <span className="barra" style={{ width: `${Math.max(1, (c.total.monto / mayor) * 100)}%` }} />
            </span>
            <span className="barra-valor">
              {activa === c.categoria ? `${c.porcentaje.toLocaleString('es-EC')} % del total` : dolares(c.total.monto)}
            </span>
          </li>
        ))}
      </ul>
      {ordenadas.length > VISIBLES && (
        <button type="button" className="enlace" onClick={() => setTodas(!todas)}>
          {todas ? 'Ver solo las principales' : `Ver las ${ordenadas.length} categorías`}
        </button>
      )}
    </>
  );
}
