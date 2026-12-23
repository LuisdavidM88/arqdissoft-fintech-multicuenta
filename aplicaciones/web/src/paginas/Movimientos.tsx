import { Link, useSearchParams } from 'react-router';
import { useAlertas, useMovimientos } from '../api/consultas';
import type { BancoId } from '../api/tipos';
import { Consulta } from '../componentes/Consulta';
import { Renglones } from '../componentes/Renglones';
import { BANCOS, NOMBRE_BANCO, sumarDias } from '../textos';

const POR_PAGINA = 20;

export function Movimientos() {
  // Los filtros van en la dirección: se pueden guardar, compartir y volver atrás
  const [parametros, setParametros] = useSearchParams();
  const leer = (clave: string) => parametros.get(clave) ?? '';
  const cambiar = (clave: string, valor: string) => setParametros((anteriores) => {
    const nuevos = new URLSearchParams(anteriores);
    if (valor) nuevos.set(clave, valor); else nuevos.delete(clave);
    if (clave !== 'pagina') nuevos.delete('pagina');
    return nuevos;
  });
  const pagina = Math.max(1, Number(leer('pagina')) || 1);
  const hasta = leer('hasta');
  const rangoInvertido = Boolean(leer('desde') && hasta && leer('desde') > hasta);
  const movimientos = useMovimientos({
    bancoId: (leer('banco') || undefined) as BancoId | undefined,
    tipo: (leer('tipo') || undefined) as 'DEBITO' | 'CREDITO' | undefined,
    desde: rangoInvertido ? undefined : leer('desde') || undefined,
    hasta: hasta && !rangoInvertido ? sumarDias(hasta, 1) : undefined,   // la API excluye el día final
    pagina,
    tamanoPagina: POR_PAGINA,
  });
  const alertas = useAlertas();
  const hayFiltros = ['banco', 'tipo', 'desde', 'hasta'].some((c) => leer(c));
  return (
    <>
      <h1>Movimientos</h1>
      <form className="filtros" onSubmit={(e) => e.preventDefault()} aria-label="Filtros">
        <label>Banco
          <select value={leer('banco')} onChange={(e) => cambiar('banco', e.target.value)}>
            <option value="">Todos</option>
            {BANCOS.map((b) => <option key={b} value={b}>{NOMBRE_BANCO[b]}</option>)}
          </select>
        </label>
        <label>Tipo
          <select value={leer('tipo')} onChange={(e) => cambiar('tipo', e.target.value)}>
            <option value="">Todos</option>
            <option value="DEBITO">Retiros</option>
            <option value="CREDITO">Depósitos</option>
          </select>
        </label>
        <label>Desde<input type="date" value={leer('desde')} onChange={(e) => cambiar('desde', e.target.value)} /></label>
        <label>Hasta<input type="date" value={hasta} onChange={(e) => cambiar('hasta', e.target.value)} /></label>
        {hayFiltros && <button type="button" className="enlace" onClick={() => setParametros({})}>Quitar filtros</button>}
      </form>
      {rangoInvertido && <p className="falla" role="alert">La fecha inicial es posterior a la final. Cámbiala para filtrar por fechas.</p>}
      <section className="hoja hoja-ancha">
        <Consulta consulta={movimientos} que="los movimientos">
          {({ elementos, total }) => {
            const paginas = Math.max(1, Math.ceil(total / POR_PAGINA));
            if (!elementos.length) {
              return hayFiltros
                ? <p className="vacio">Ningún movimiento cumple estos filtros.</p>
                : <p className="vacio">Aún no hay movimientos. <Link to="/bancos/conectar">Conecta un banco</Link> para traerlos.</p>;
            }
            return (
              <>
                <Renglones movimientos={elementos} alertas={alertas.data ?? []} titulo="Movimientos de tus cuentas" />
                <nav className="paginas" aria-label="Páginas">
                  <button type="button" className="boton boton-claro" disabled={pagina <= 1} onClick={() => cambiar('pagina', String(pagina - 1))}>Más recientes</button>
                  <span>Página {pagina} de {paginas}, {total} {total === 1 ? 'movimiento' : 'movimientos'}</span>
                  <button type="button" className="boton boton-claro" disabled={pagina >= paginas} onClick={() => cambiar('pagina', String(pagina + 1))}>Más antiguos</button>
                </nav>
              </>
            );
          }}
        </Consulta>
      </section>
    </>
  );
}
