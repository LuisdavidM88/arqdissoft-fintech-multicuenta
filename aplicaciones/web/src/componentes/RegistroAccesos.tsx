import type { RegistroAuditoria } from '../api/tipos';
import { detalleDe, fechaYHora, queHizo, quien } from '../textos';

export function RegistroAccesos({ registros, propio = false }: { registros: RegistroAuditoria[]; propio?: boolean }) {
  if (!registros.length) {
    return <p className="vacio">No hay accesos registrados.</p>;
  }
  return (
    <div className="desplazable" tabIndex={0} role="region" aria-label="Registro de accesos">
      <table className="tabla">
        <thead><tr><th scope="col">Cuándo</th><th scope="col">Quién</th><th scope="col">Qué</th><th scope="col">Detalle</th></tr></thead>
        <tbody>
          {registros.map((r) => (
            <tr key={r.id}>
              <td className="cuando"><time dateTime={r.fecha}>{fechaYHora(r.fecha)}</time></td>
              <td>{quien(r.actor, propio)}</td>
              <td>{queHizo(r)}</td>
              <td>{detalleDe(r)}</td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}
