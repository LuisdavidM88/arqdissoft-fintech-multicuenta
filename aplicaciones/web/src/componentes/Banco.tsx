import type { BancoId } from '../api/tipos';
import { NOMBRE_BANCO } from '../textos';

export function Banco({ id }: { id: BancoId }) {
  return <span className={`banco ${id.toLowerCase()}`}>{NOMBRE_BANCO[id]}</span>;
}
