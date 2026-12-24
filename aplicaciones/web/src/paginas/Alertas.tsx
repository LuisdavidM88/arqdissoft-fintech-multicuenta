import { useState, type FormEvent } from 'react';
import { Link } from 'react-router';
import { useAlertas, useBorrarRegla, useCambiarAlerta, useGuardarRegla, useMovimientos, useReglas } from '../api/consultas';
import type { Alerta, Regla, ReglaCrear, TipoRegla } from '../api/tipos';
import { mensajeDe, useAvisar } from '../componentes/avisos';
import { Banco } from '../componentes/Banco';
import { Consulta } from '../componentes/Consulta';
import { Dialogo } from '../componentes/Dialogo';
import { REGLAS, concepto, dolares, fechaYHora, senales } from '../textos';

export function Alertas() {
  const alertas = useAlertas();
  // Algunos bancos no informan el comercio: se usa la descripción del movimiento
  const { data: recientes } = useMovimientos({ pagina: 1, tamanoPagina: 100 });
  const nombre = (a: Alerta) => {
    const movimiento = recientes?.elementos.find((m) => m.id === a.movimientoId);
    return a.comercio || (movimiento && concepto(movimiento)) || 'Movimiento sin nombre';
  };
  return (
    <>
      <h1>Alertas</h1>
      <div className="dos-columnas columnas-alertas">
        <section aria-label="Movimientos por revisar">
          <Consulta consulta={alertas} que="las alertas">
            {(lista) => lista.length === 0
              ? (
                <p className="hoja vacio">
                  No hay nada por revisar. Solo se vigilan los bancos que autorizaste en{' '}
                  <Link to="/bancos">Bancos</Link> para avisarte de movimientos inusuales.
                </p>
              )
              : <ul className="alertas">{lista.map((a) => <UnaAlerta key={a.id} alerta={a} nombre={nombre(a)} />)}</ul>}
          </Consulta>
        </section>
        <Reglas />
      </div>
    </>
  );
}

function UnaAlerta({ alerta, nombre }: { alerta: Alerta; nombre: string }) {
  const cambiar = useCambiarAlerta();
  const avisar = useAvisar();
  const [noEsMio, setNoEsMio] = useState(false);
  const enviar = (cambio: { leida?: boolean; reconocida?: boolean }, mensaje?: string) =>
    cambiar.mutate({ id: alerta.id, ...cambio }, {
      onSuccess: () => mensaje && avisar(mensaje),
      onError: (e) => avisar(mensajeDe(e), 'error'),
    });
  const esMio = () => enviar({ leida: true, reconocida: true }, 'Listo, no volveremos a marcar ese comercio como nuevo.');
  return (
    <li className={`hoja alerta ${alerta.reconocida ? '' : 'alerta-abierta'}`}>
      <div className="alerta-cabeza">
        <h2>{nombre}{!alerta.leida && <span className="nueva">Nueva</span>}</h2>
        <p className="alerta-monto">{dolares(alerta.importe.monto)}</p>
      </div>
      <p className="alerta-donde"><Banco id={alerta.bancoId} /> <time dateTime={alerta.fechaMovimiento}>{fechaYHora(alerta.fechaMovimiento)}</time></p>
      <ul className="senales">{senales(alerta.motivo).map((s) => <li key={s}>{s}</li>)}</ul>
      {alerta.reconocida && <p className="hecha">Confirmaste que es tuyo</p>}
      {!alerta.reconocida && !noEsMio && (
        <>
          {/* El servicio guarda si la alerta se leyó y si se reconoció: leída y sin reconocer es todo lo que se puede afirmar */}
          {alerta.leida && <p><strong>La viste, pero no confirmaste que sea tuyo</strong></p>}
          <div className="acciones acciones-chicas">
            <button type="button" className="boton" disabled={cambiar.isPending} onClick={esMio}>Es mío</button>
            <button type="button" className="boton boton-claro" onClick={() => { setNoEsMio(true); if (!alerta.leida) enviar({ leida: true }); }}>No lo reconozco</button>
            {!alerta.leida && <button type="button" className="enlace" disabled={cambiar.isPending} onClick={() => enviar({ leida: true })}>Marcar como leída</button>}
          </div>
        </>
      )}
      {!alerta.reconocida && noEsMio && (
        <div className="consejo" role="status">
          <p><strong className="no-es-mio">Marcaste que no lo reconoces</strong></p>
          <p>
            Llama ahora a tu banco con el número que aparece en tu tarjeta y pide bloquear la cuenta. Desde aquí solo se
            consultan tus datos: no se pueden hacer ni detener pagos.
          </p>
          <button type="button" className="enlace" disabled={cambiar.isPending} onClick={esMio}>Me equivoqué, sí es mío</button>
        </div>
      )}
    </li>
  );
}

function Reglas() {
  const reglas = useReglas();
  const guardar = useGuardarRegla();
  const borrar = useBorrarRegla();
  const avisar = useAvisar();
  const [nueva, setNueva] = useState(false);
  const alternar = (regla: Regla) => guardar.mutate({ id: regla.id, regla: { ...aCuerpo(regla), activa: !regla.activa } }, {
    onError: (e) => avisar(mensajeDe(e), 'error'),
  });
  // Responde al toque; si el servidor no lo acepta, vuelve a su sitio
  const estaActiva = (r: Regla) =>
    guardar.isPending && guardar.variables.id === r.id ? Boolean(guardar.variables.regla.activa) : r.activa;
  return (
    <section className="hoja" aria-labelledby="titulo-reglas">
      <h2 id="titulo-reglas">Tus reglas</h2>
      <p>Siempre te avisamos de los gastos muy por encima de lo habitual. Aquí agregas lo que además te importa.</p>
      <Consulta consulta={reglas} que="las reglas">
        {(lista) => (
          <ul className="reglas">
            {lista.map((r) => (
              <li key={r.id}>
                <label className="interruptor">
                  <input type="checkbox" role="switch" checked={estaActiva(r)} disabled={guardar.isPending} onChange={() => alternar(r)} />
                  <span><strong>{describir(r)}</strong><small>Por {canales(r)}</small></span>
                </label>
                <button type="button" className="enlace" aria-label={`Borrar la regla: ${describir(r)}`} disabled={borrar.isPending}
                  onClick={() => borrar.mutate(r.id, { onSuccess: () => avisar('Regla borrada.'), onError: (e) => avisar(mensajeDe(e), 'error') })}>Borrar</button>
              </li>
            ))}
          </ul>
        )}
      </Consulta>
      <button type="button" className="boton boton-claro" onClick={() => setNueva(true)}>Agregar regla</button>
      {nueva && <NuevaRegla alCerrar={() => setNueva(false)} />}
    </section>
  );
}

const canales = (r: Regla) => r.canales.map((c) => (c === 'push' ? 'notificación en el móvil' : 'correo')).join(' y ');

function describir(r: Regla): string {
  if (r.tipo === 'MONTO_MAXIMO') return `Débitos de más de ${dolares(r.montoMaximo ?? 0)}`;
  if (r.tipo === 'HORARIO') return `Débitos entre las ${r.horaDesde?.slice(0, 5)} y las ${r.horaHasta?.slice(0, 5)}`;
  return 'Pagos en un comercio nuevo';
}

const aCuerpo = (r: Regla): ReglaCrear => ({
  tipo: r.tipo, canales: r.canales, activa: r.activa,
  ...(r.tipo === 'MONTO_MAXIMO' && { montoMaximo: r.montoMaximo }),
  ...(r.tipo === 'HORARIO' && { horaDesde: r.horaDesde?.slice(0, 5), horaHasta: r.horaHasta?.slice(0, 5) }),
}) as ReglaCrear;

function NuevaRegla({ alCerrar }: { alCerrar: () => void }) {
  const guardar = useGuardarRegla();
  const avisar = useAvisar();
  const [tipo, setTipo] = useState<TipoRegla>('MONTO_MAXIMO');
  const [falta, setFalta] = useState('');
  const enviar = (e: FormEvent<HTMLFormElement>) => {
    e.preventDefault();
    const datos = new FormData(e.currentTarget);
    const elegidos = datos.getAll('canales') as ('push' | 'correo')[];
    if (!elegidos.length) {
      setFalta('Elige al menos una forma de avisarte.');
      return;
    }
    const regla = {
      tipo, canales: elegidos, activa: true,
      ...(tipo === 'MONTO_MAXIMO' && { montoMaximo: Number(datos.get('monto')) }),
      ...(tipo === 'HORARIO' && { horaDesde: datos.get('desde'), horaHasta: datos.get('hasta') }),
    } as ReglaCrear;
    guardar.mutate({ regla }, {
      onSuccess: () => { avisar('Regla agregada.'); alCerrar(); },
      onError: (error) => setFalta(mensajeDe(error)),
    });
  };
  return (
    <Dialogo titulo="Agregar regla" alCerrar={alCerrar}>
      <form onSubmit={enviar}>
        <fieldset className="opciones">
          <legend>¿Qué quieres vigilar?</legend>
          {(Object.keys(REGLAS) as TipoRegla[]).map((t) => (
            <label key={t} className="opcion">
              <input type="radio" name="tipo" checked={tipo === t} onChange={() => setTipo(t)} />
              <span><strong>{REGLAS[t].nombre}</strong><small>{REGLAS[t].explicacion}</small></span>
            </label>
          ))}
        </fieldset>
        {tipo === 'MONTO_MAXIMO' && (
          <label>Avisar desde este monto, en dólares<input name="monto" type="number" min="0.01" step="0.01" required inputMode="decimal" defaultValue="200" /></label>
        )}
        {tipo === 'HORARIO' && (
          <div className="en-fila">
            <label>Desde<input name="desde" type="time" required defaultValue="23:00" /></label>
            <label>Hasta<input name="hasta" type="time" required defaultValue="06:00" /></label>
          </div>
        )}
        <fieldset className="opciones">
          <legend>¿Cómo te avisamos?</legend>
          <label className="opcion"><input type="checkbox" name="canales" value="correo" defaultChecked /><span>Por correo</span></label>
          <label className="opcion"><input type="checkbox" name="canales" value="push" /><span>Notificación en la app móvil</span></label>
        </fieldset>
        {falta && <p className="falla" role="alert">{falta}</p>}
        <div className="acciones">
          <button type="submit" className="boton" disabled={guardar.isPending}>Agregar regla</button>
          <button type="button" className="boton boton-claro" onClick={alCerrar}>Cancelar</button>
        </div>
      </form>
    </Dialogo>
  );
}
