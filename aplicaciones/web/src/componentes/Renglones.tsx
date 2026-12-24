import type { Alerta, Movimiento } from '../api/tipos';
import { concepto, fecha, fechaCorta, monto, senales, situacion } from '../textos';
import { Banco } from './Banco';

interface Propiedades { movimientos: Movimiento[]; alertas: Alerta[]; titulo: string; compacta?: boolean }

/** La libreta: un renglón por movimiento. Lo inusual que aún no se reconoce queda resaltado, como con marcador. */
export function Renglones({ movimientos, alertas, titulo, compacta }: Propiedades) {
  const porRevisar = new Map(alertas.filter((a) => !a.reconocida).map((a) => [a.movimientoId, a]));
  return (
    <table className={`renglones ${compacta ? 'renglones-compacta' : ''}`}>
      <caption className="solo-lector">{titulo}</caption>
      <thead>
        <tr>
          <th scope="col">Fecha</th>
          <th scope="col">Concepto</th>
          <th scope="col" className="col-banco">Banco</th>
          <th scope="col" className="cifra">Retiros</th>
          <th scope="col" className="cifra">Depósitos</th>
        </tr>
      </thead>
      <tbody>
        {movimientos.map((m) => {
          const alerta = porRevisar.get(m.id);
          return (
            <tr key={m.id} className={alerta ? 'resaltado' : undefined}>
              <td className="cuando"><time dateTime={m.fecha}>{compacta ? fechaCorta(m.fecha) : fecha(m.fecha)}</time></td>
              <td>
                <span className="concepto">{concepto(m)}</span>
                {alerta && <span className="motivo">{situacion(alerta)}: {compacta ? senales(alerta.motivo)[0] : senales(alerta.motivo).join('. ')}</span>}
                <span className="banco-en-concepto"><Banco id={m.bancoId} /></span>
              </td>
              <td className="col-banco"><Banco id={m.bancoId} /></td>
              <td className="cifra">{m.tipo === 'DEBITO' ? monto(m.importe.monto) : ''}</td>
              <td className="cifra deposito">{m.tipo === 'CREDITO' ? monto(m.importe.monto) : ''}</td>
            </tr>
          );
        })}
      </tbody>
    </table>
  );
}
