import type { FormEvent } from 'react';
import { useSearchParams } from 'react-router';
import { useAuditoria } from '../../api/consultas';
import { Consulta } from '../../componentes/Consulta';
import { RegistroAccesos } from '../../componentes/RegistroAccesos';

const FORMATO = '[0-9a-fA-F]{8}(-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}';

export function Auditoria() {
  const [parametros, setParametros] = useSearchParams();
  const titular = parametros.get('titular') ?? '';
  const auditoria = useAuditoria(titular, new RegExp(`^${FORMATO}$`).test(titular));
  const buscar = (e: FormEvent<HTMLFormElement>) => {
    e.preventDefault();
    setParametros({ titular: String(new FormData(e.currentTarget).get('titular')).trim() });
  };
  return (
    <>
      <h1>Auditoría de un titular</h1>
      <p className="entradilla">Tu consulta también queda registrada y el titular la puede ver.</p>
      <form className="filtros" onSubmit={buscar} key={titular}>
        <label className="campo-ancho">Identificador del titular
          <input name="titular" required pattern={FORMATO} title="Identificador completo, como 7c1e0b52-…" defaultValue={titular} autoComplete="off" />
        </label>
        <button type="submit" className="boton">Consultar</button>
      </form>
      {titular && (
        <section className="hoja hoja-ancha">
          <Consulta consulta={auditoria} que="la auditoría">{(lista) => <RegistroAccesos registros={lista} />}</Consulta>
        </section>
      )}
    </>
  );
}
