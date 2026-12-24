import { useState } from 'react';
import { Link } from 'react-router';
import {
  useAlertas, useCuentas, useDatosTitular, useGastos, useMovimientos, useRecomendaciones, useRectificar,
  useResponderRecomendacion, useSincronizar, useUltimoMes,
} from '../api/consultas';
import type { Cuenta, Sincronizacion } from '../api/tipos';
import { mensajeDe, useAvisar } from '../componentes/avisos';
import { Banco } from '../componentes/Banco';
import { Consulta } from '../componentes/Consulta';
import { Gastos } from '../componentes/Gastos';
import { Renglones } from '../componentes/Renglones';
import type { Sesion } from '../sesion/useSesion';
import { conSigno, dolares, fechaYHora, hoy, mesLargo, NOMBRE_BANCO, nombreCuenta, soloHora, sumarMeses } from '../textos';

export function Libreta({ sesion }: { sesion: Sesion }) {
  const cuentas = useCuentas();
  return (
    <Consulta consulta={cuentas} que="tu libreta">
      {({ cuentas: lista, saldoConsolidado }) =>
        lista.length === 0 ? <PrimerUso sesion={sesion} /> : (
          <>
            <ConfirmarCorreo sesion={sesion} />
            <LibretaAbierta cuentas={lista} total={saldoConsolidado.monto} />
            <div className="dos-columnas">
              <GastosDelMes />
              <Ahorro />
            </div>
          </>
        )}
    </Consulta>
  );
}

function PrimerUso({ sesion }: { sesion: Sesion }) {
  return (
    <section className="hoja primer-uso">
      <h1>{sesion.nombre ? `${sesion.nombre.split(' ')[0]}, tu` : 'Tu'} libreta está en blanco</h1>
      <p>Conecta tu primer banco para ver aquí su saldo y sus movimientos. Solo se consulta lo que tú autorices.</p>
      <Link className="boton" to="/bancos/conectar">Conectar un banco</Link>
    </section>
  );
}

/** Página izquierda: cuánto hay y dónde. Página derecha: los últimos renglones. */
function LibretaAbierta({ cuentas, total }: { cuentas: Cuenta[]; total: number }) {
  const movimientos = useMovimientos({ pagina: 1, tamanoPagina: 8 });
  const alertas = useAlertas();
  const sincronizar = useSincronizar();
  const avisar = useAvisar();
  const actualizar = () => sincronizar.mutate(undefined, {
    onSuccess: (s) => avisar(resumen(s), s.estado === 'COMPLETADA' ? 'bien' : 'error'),
    onError: (e) => avisar(mensajeDe(e), 'error'),
  });
  return (
    <section className="libreta" aria-labelledby="titulo-libreta">
      <div className="pagina-izquierda">
        <h1 id="titulo-libreta">Tienes en total</h1>
        <p className="saldo-total">{dolares(total)}</p>
        <SinRevisar />
        <ul className="cuentas">
          {cuentas.map((c) => (
            <li key={c.id}>
              <span className="cuenta-datos">
                <Banco id={c.bancoId} />
                <span>{nombreCuenta(c)} <span className="numero-cuenta">{c.numeroEnmascarado.replace(/\*+/, 'terminada en ')}</span></span>
                {!c.esReciente && (
                  <span className="desactualizado">El banco no responde. Saldo de las {soloHora(c.saldoObtenidoEn)} del {fechaYHora(c.saldoObtenidoEn).split(',')[0]}.</span>
                )}
              </span>
              <span className="cuenta-saldo">{dolares(c.saldo.monto)}</span>
            </li>
          ))}
        </ul>
        <div className="acciones">
          <button type="button" className="boton" disabled={sincronizar.isPending} onClick={actualizar}>
            {sincronizar.isPending ? 'Actualizando…' : 'Actualizar movimientos'}
          </button>
          <Link className="boton boton-claro" to="/bancos/conectar">Conectar otro banco</Link>
        </div>
      </div>
      <div className="pagina-derecha">
        <div className="titulo-y-enlace">
          <h2>Últimos movimientos</h2>
          <Link to="/movimientos">Ver todos</Link>
        </div>
        <Consulta consulta={movimientos} que="los movimientos">
          {({ elementos }) => elementos.length
            ? <Renglones movimientos={elementos} alertas={alertas.data ?? []} titulo="Últimos movimientos" compacta />
            : <p className="vacio">Todavía no hay movimientos. Usa «Actualizar movimientos» para traerlos de tus bancos.</p>}
        </Consulta>
      </div>
    </section>
  );
}

/** Lo urgente va junto al total: sin esto, un movimiento inusual solo se notaría en el número del menú. */
function SinRevisar() {
  const nuevas = useAlertas().data?.filter((a) => !a.leida) ?? [];
  if (nuevas.length === 0) return null;
  const [ultima] = nuevas;
  const cual = `${ultima.comercio ? `${ultima.comercio}, ` : ''}${dolares(ultima.importe.monto)} en el ${NOMBRE_BANCO[ultima.bancoId]}`;
  return (
    <Link className="sin-revisar" to="/alertas">
      <span>
        <strong>{nuevas.length === 1 ? 'Tienes 1 movimiento por revisar' : `Tienes ${nuevas.length} movimientos por revisar`}</strong>{' '}
        <span className="sin-revisar-cual">{nuevas.length > 1 ? `El último: ${cual}` : cual}</span>
      </span>{' '}
      <span className="sin-revisar-ir">Revisar</span>
    </Link>
  );
}

export function resumen(s: Sincronizacion): string {
  const nuevos = s.bancos.reduce((suma, b) => suma + b.movimientosNuevos, 0);
  const cuantos = nuevos === 0 ? 'No hay movimientos nuevos' : nuevos === 1 ? '1 movimiento nuevo' : `${nuevos} movimientos nuevos`;
  const caidos = s.bancos.filter((b) => b.estado === 'BANCO_NO_DISPONIBLE').map((b) => NOMBRE_BANCO[b.bancoId]);
  return caidos.length ? `${cuantos}. No respondió: ${caidos.join(', ')}. Intenta más tarde.` : `${cuantos}.`;
}

function GastosDelMes() {
  const ultimoMes = useUltimoMes();
  const [elegido, setElegido] = useState<string>();
  const mes = elegido ?? ultimoMes;
  const gastos = useGastos(mes);
  const actual = hoy().slice(0, 7);
  const meses = Array.from({ length: 4 }, (_, i) => sumarMeses(`${actual}-01`, -i).slice(0, 7));
  if (mes && !meses.includes(mes)) meses.push(mes);
  return (
    <section className="hoja" aria-labelledby="titulo-gastos">
      <div className="titulo-y-enlace">
        <h2 id="titulo-gastos">En qué gastaste</h2>
        <label className="solo-lector" htmlFor="mes">Mes</label>
        <select id="mes" value={mes ?? actual} onChange={(e) => setElegido(e.target.value)}>
          {meses.map((m) => <option key={m} value={m}>{mesLargo(m)}</option>)}
        </select>
      </div>
      <Consulta consulta={gastos} que="los gastos">
        {(g) => g.categorias.length ? <Gastos gastos={g} /> : (
          <p className="vacio">
            No hay gastos en {mesLargo(g.mes)}. Aquí solo entran los bancos que autorizaste para{' '}
            <Link to="/bancos">recomendarte cómo ahorrar</Link>.
          </p>
        )}
      </Consulta>
    </section>
  );
}

function Ahorro() {
  const recomendaciones = useRecomendaciones();
  const responder = useResponderRecomendacion();
  const avisar = useAvisar();
  const contestar = (id: string, estado: 'ACEPTADA' | 'DESCARTADA') => responder.mutate({ id, estado }, {
    onSuccess: () => avisar(estado === 'ACEPTADA' ? 'Guardada entre las que vas a hacer.' : 'Descartada.'),
    onError: (e) => avisar(mensajeDe(e), 'error'),
  });
  return (
    <section className="hoja" aria-labelledby="titulo-ahorro">
      <h2 id="titulo-ahorro">Dónde puedes ahorrar</h2>
      <Consulta consulta={recomendaciones} que="las recomendaciones">
        {(lista) => lista.length === 0
          ? <p className="vacio">Todavía no hay recomendaciones. Aparecen cuando un banco autorizado para esto tiene movimientos.</p>
          : (
            <ul className="recomendaciones">
              {lista.map((r) => (
                <li key={r.id}>
                  <div>
                    <h3>{conSigno(r.titulo)}</h3>
                    <p>{conSigno(r.descripcion)}</p>
                    {r.estado === 'ACEPTADA'
                      ? <p className="hecha">La vas a hacer</p>
                      : (
                        <div className="acciones acciones-chicas">
                          <button type="button" className="boton boton-claro" disabled={responder.isPending} onClick={() => contestar(r.id, 'ACEPTADA')}>La voy a hacer</button>
                          <button type="button" className="enlace" disabled={responder.isPending} onClick={() => contestar(r.id, 'DESCARTADA')}>Descartar</button>
                        </div>
                      )}
                  </div>
                  <p className="ahorro">{dolares(r.ahorroEstimadoMensual.monto)}<small>al mes</small></p>
                </li>
              ))}
            </ul>
          )}
      </Consulta>
    </section>
  );
}

const claveContacto = (id: string) => `multicuenta.contacto.${id}`;
function contactoListo(id: string) {
  try { return localStorage.getItem(claveContacto(id)) === '1'; } catch { return false; }
}
function marcarContacto(id: string) {
  try { localStorage.setItem(claveContacto(id), '1'); } catch { /* se volverá a preguntar */ }
}

/** Los avisos por correo salen a la dirección que el titular confirma; no se copia sola desde el inicio de sesión. */
function ConfirmarCorreo({ sesion }: { sesion: Sesion }) {
  const [listo, setListo] = useState(() => contactoListo(sesion.id));
  const datos = useDatosTitular(!listo);
  const rectificar = useRectificar();
  const avisar = useAvisar();
  if (listo || !datos.data || !sesion.correo) return null;
  if (datos.data.correo) {
    marcarContacto(sesion.id);
    return null;
  }
  const confirmar = () => rectificar.mutate({ nombre: sesion.nombre || undefined, correo: sesion.correo }, {
    onSuccess: () => { marcarContacto(sesion.id); setListo(true); avisar(`Los avisos llegarán a ${sesion.correo}.`); },
    onError: (e) => avisar(mensajeDe(e), 'error'),
  });
  return (
    <div className="franja">
      <p>¿Enviamos los avisos de movimientos inusuales a <strong>{sesion.correo}</strong>?</p>
      <div className="acciones">
        <button type="button" className="boton" disabled={rectificar.isPending} onClick={confirmar}>Sí, a ese correo</button>
        <Link className="boton boton-claro" to="/mis-datos">Usar otro</Link>
      </div>
    </div>
  );
}
