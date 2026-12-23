import { useState, type FormEvent } from 'react';
import { Link } from 'react-router';
import { useAtenderSolicitud, useSolicitudes } from '../../api/consultas';
import type { EstadoSolicitud, Solicitud } from '../../api/tipos';
import { mensajeDe, useAvisar } from '../../componentes/avisos';
import { Consulta } from '../../componentes/Consulta';
import { Dialogo } from '../../componentes/Dialogo';
import { ESTADO_SOLICITUD, fechaYHora } from '../../textos';

const TIPO = { ELIMINACION: 'Eliminación', OPOSICION: 'Oposición' };
const cerrada = (s: Solicitud) => s.estado === 'ATENDIDA' || s.estado === 'RECHAZADA';

export function Solicitudes() {
  const [estado, setEstado] = useState<EstadoSolicitud | ''>('RECIBIDA');
  const [abierta, setAbierta] = useState<Solicitud | null>(null);
  const solicitudes = useSolicitudes(estado || undefined);
  return (
    <>
      <h1>Solicitudes de los titulares</h1>
      <form className="filtros" onSubmit={(e) => e.preventDefault()}>
        <label>Estado
          <select value={estado} onChange={(e) => setEstado(e.target.value as EstadoSolicitud | '')}>
            <option value="">Todas</option>
            {Object.entries(ESTADO_SOLICITUD).map(([valor, nombre]) => <option key={valor} value={valor}>{nombre}</option>)}
          </select>
        </label>
      </form>
      <section className="hoja hoja-ancha">
        <Consulta consulta={solicitudes} que="las solicitudes">
          {(lista) => lista.length === 0 ? <p className="vacio">No hay solicitudes en este estado.</p> : (
            <div className="desplazable" tabIndex={0} role="region" aria-label="Solicitudes">
              <table className="tabla">
                <thead><tr><th scope="col">Recibida</th><th scope="col">Tipo</th><th scope="col">Titular</th><th scope="col">Motivo</th><th scope="col">Estado</th><th scope="col"><span className="solo-lector">Acción</span></th></tr></thead>
                <tbody>
                  {lista.map((s) => (
                    <tr key={s.id}>
                      <td className="cuando">{fechaYHora(s.creadaEn)}</td>
                      <td>{TIPO[s.tipo]}</td>
                      <td><Link to={`/soporte/auditoria?titular=${s.titularId}`} title={s.titularId}>{s.titularId.slice(0, 8)}</Link></td>
                      <td>{s.motivo}{s.respuesta && <small>Respuesta: {s.respuesta}</small>}</td>
                      <td><span className={`estado estado-${s.estado.toLowerCase()}`}>{ESTADO_SOLICITUD[s.estado]}</span></td>
                      <td>{!cerrada(s) && <button type="button" className="boton boton-claro" onClick={() => setAbierta(s)}>Responder</button>}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </Consulta>
      </section>
      {abierta && <Responder solicitud={abierta} alCerrar={() => setAbierta(null)} />}
    </>
  );
}

function Responder({ solicitud, alCerrar }: { solicitud: Solicitud; alCerrar: () => void }) {
  const atender = useAtenderSolicitud();
  const avisar = useAvisar();
  const [estado, setEstado] = useState<EstadoSolicitud>(solicitud.estado === 'RECIBIDA' ? 'EN_REVISION' : 'ATENDIDA');
  const [falla, setFalla] = useState('');
  const borra = solicitud.tipo === 'ELIMINACION' && estado === 'ATENDIDA';
  const enviar = (e: FormEvent<HTMLFormElement>) => {
    e.preventDefault();
    const respuesta = String(new FormData(e.currentTarget).get('respuesta')).trim();
    atender.mutate({ id: solicitud.id, estado, respuesta }, {
      onSuccess: () => { avisar(`Solicitud ${ESTADO_SOLICITUD[estado].toLowerCase()}.`); alCerrar(); },
      onError: (error) => setFalla(mensajeDe(error)),
    });
  };
  return (
    <Dialogo titulo={`Responder: ${TIPO[solicitud.tipo].toLowerCase()}`} alCerrar={alCerrar}>
      <form onSubmit={enviar}>
        {solicitud.motivo && <p>Motivo: {solicitud.motivo}</p>}
        <fieldset className="opciones">
          <legend>Nuevo estado</legend>
          {(['EN_REVISION', 'ATENDIDA', 'RECHAZADA'] as const).filter((x) => x !== solicitud.estado).map((x) => (
            <label key={x} className="opcion">
              <input type="radio" name="estado" checked={estado === x} onChange={() => setEstado(x)} />
              <span>{ESTADO_SOLICITUD[x]}</span>
            </label>
          ))}
        </fieldset>
        <label>Respuesta para el titular<textarea name="respuesta" required maxLength={500} rows={3} /></label>
        {borra && (
          <p className="falla" role="status">
            Al guardar se retiran todos sus permisos y se borran sus cuentas, movimientos, contacto y usuario. No se puede deshacer.
          </p>
        )}
        {falla && <p className="falla" role="alert">{falla}</p>}
        <div className="acciones">
          <button type="submit" className={`boton ${borra ? 'boton-peligro' : ''}`} disabled={atender.isPending}>{borra ? 'Eliminar sus datos' : 'Guardar respuesta'}</button>
          <button type="button" className="boton boton-claro" onClick={alCerrar}>Cancelar</button>
        </div>
      </form>
    </Dialogo>
  );
}
