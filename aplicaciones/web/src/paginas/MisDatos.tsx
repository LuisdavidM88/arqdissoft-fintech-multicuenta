import { useRef, useState, type FormEvent } from 'react';
import { useQueryClient } from '@tanstack/react-query';
import { descargar } from '../api/cliente';
import { useAuditoria, useCrearSolicitud, useDatosTitular, useRectificar, useSolicitudes } from '../api/consultas';
import type { DatosTitular, Solicitud } from '../api/tipos';
import { mensajeDe, useAvisar } from '../componentes/avisos';
import { Consulta } from '../componentes/Consulta';
import { Dialogo } from '../componentes/Dialogo';
import { RegistroAccesos } from '../componentes/RegistroAccesos';
import type { Sesion } from '../sesion/useSesion';
import { ESTADO_SOLICITUD, TIPO_SOLICITUD, fecha, hoy } from '../textos';

export function MisDatos({ sesion }: { sesion: Sesion }) {
  const datos = useDatosTitular();
  const auditoria = useAuditoria();
  return (
    <>
      <h1>Mis datos</h1>
      <div className="dos-columnas">
        <Consulta consulta={datos} que="tus datos">{(d) => <Contacto datos={d} sesion={sesion} />}</Consulta>
        <div className="pila">
          <Descargas />
          <MisSolicitudes />
        </div>
      </div>
      <section className="hoja hoja-ancha" aria-labelledby="titulo-registro">
        <h2 id="titulo-registro">Quién ha visto o cambiado tus datos</h2>
        <Consulta consulta={auditoria} que="el registro">{(lista) => <RegistroAccesos registros={lista} propio />}</Consulta>
      </section>
    </>
  );
}

function Contacto({ datos, sesion }: { datos: DatosTitular; sesion: Sesion }) {
  const rectificar = useRectificar();
  const avisar = useAvisar();
  const [falla, setFalla] = useState('');
  const enviar = (e: FormEvent<HTMLFormElement>) => {
    e.preventDefault();
    const formulario = new FormData(e.currentTarget);
    const cambio = Object.fromEntries(
      (['nombre', 'correo', 'telefono'] as const)
        .map((c) => [c, String(formulario.get(c)).trim()] as const)
        .filter(([c, valor]) => valor && valor !== (datos[c] ?? '')),
    );
    if (!Object.keys(cambio).length) {
      setFalla('No cambiaste ningún dato.');
      return;
    }
    setFalla('');
    rectificar.mutate(cambio, { onSuccess: () => avisar('Datos guardados.'), onError: (e2) => setFalla(mensajeDe(e2)) });
  };
  return (
    <section className="hoja" aria-labelledby="titulo-contacto">
      <h2 id="titulo-contacto">Contacto</h2>
      <p>A este correo llegan los avisos de movimientos inusuales. El correo con el que inicias sesión no cambia.</p>
      <form onSubmit={enviar}>
        <label>Nombre<input name="nombre" maxLength={80} autoComplete="name" defaultValue={datos.nombre ?? sesion.nombre} /></label>
        <label>Correo<input name="correo" type="email" maxLength={120} autoComplete="email" defaultValue={datos.correo ?? sesion.correo} /></label>
        <label>Teléfono<input name="telefono" type="tel" autoComplete="tel" pattern="\+?[0-9]{9,15}" title="Entre 9 y 15 números; puede empezar con +" defaultValue={datos.telefono ?? ''} /></label>
        {falla && <p className="falla" role="alert">{falla}</p>}
        <button type="submit" className="boton" disabled={rectificar.isPending}>Guardar datos</button>
      </form>
    </section>
  );
}

function Descargas() {
  const avisar = useAvisar();
  const consultas = useQueryClient();
  const bajar = async (formato: 'json' | 'csv') => {
    try {
      const contenido = await descargar('/v1/titular/datos', { consulta: { formato } });
      const enlace = document.createElement('a');
      enlace.href = URL.createObjectURL(contenido);
      enlace.download = `mis-datos-${hoy()}.${formato}`;
      enlace.click();
      URL.revokeObjectURL(enlace.href);
      void consultas.invalidateQueries({ queryKey: ['auditoria'] });
    } catch (e) {
      avisar(mensajeDe(e), 'error');
    }
  };
  return (
    <section className="hoja" aria-labelledby="titulo-descargas">
      <h2 id="titulo-descargas">Llevarte tus datos</h2>
      <p>Descarga tu contacto, tus permisos y tus cuentas. El CSV se abre en Excel; el JSON sirve para otra aplicación.</p>
      <div className="acciones">
        <button type="button" className="boton boton-claro" onClick={() => void bajar('csv')}>Descargar CSV</button>
        <button type="button" className="boton boton-claro" onClick={() => void bajar('json')}>Descargar JSON</button>
      </div>
    </section>
  );
}

function MisSolicitudes() {
  const solicitudes = useSolicitudes();
  const [tipo, setTipo] = useState<Solicitud['tipo'] | null>(null);
  return (
    <section className="hoja" aria-labelledby="titulo-solicitudes">
      <h2 id="titulo-solicitudes">Solicitudes</h2>
      <p>Las atiende un analista de soporte y verás aquí su respuesta.</p>
      <Consulta consulta={solicitudes} que="tus solicitudes">
        {(lista) => (
          <ul className="solicitudes">
            {lista.map((s) => (
              <li key={s.id}>
                <strong>{TIPO_SOLICITUD[s.tipo]}</strong> <span className={`estado estado-${s.estado.toLowerCase()}`}>{ESTADO_SOLICITUD[s.estado]}</span>
                <small>Enviada el {fecha(s.creadaEn)}{s.respuesta && `. Respuesta: ${s.respuesta}`}</small>
              </li>
            ))}
          </ul>
        )}
      </Consulta>
      <div className="acciones">
        <button type="button" className="boton boton-claro" onClick={() => setTipo('OPOSICION')}>Oponerme a un uso</button>
        <button type="button" className="enlace enlace-peligro" onClick={() => setTipo('ELIMINACION')}>Eliminar mi cuenta y mis datos</button>
      </div>
      {tipo && <NuevaSolicitud tipo={tipo} alCerrar={() => setTipo(null)} />}
    </section>
  );
}

function NuevaSolicitud({ tipo, alCerrar }: { tipo: Solicitud['tipo']; alCerrar: () => void }) {
  const crear = useCrearSolicitud();
  const avisar = useAvisar();
  const llave = useRef(crypto.randomUUID());
  const [falla, setFalla] = useState('');
  const elimina = tipo === 'ELIMINACION';
  const enviar = (e: FormEvent<HTMLFormElement>) => {
    e.preventDefault();
    const motivo = String(new FormData(e.currentTarget).get('motivo')).trim();
    crear.mutate({ tipo, motivo: motivo || undefined, llave: llave.current }, {
      onSuccess: () => { avisar('Solicitud enviada.'); alCerrar(); },
      onError: (error) => setFalla(mensajeDe(error)),
    });
  };
  return (
    <Dialogo titulo={elimina ? 'Eliminar mi cuenta y mis datos' : 'Oponerme a un uso de mis datos'} alCerrar={alCerrar}>
      <form onSubmit={enviar}>
        {elimina
          ? <p>Cuando soporte la atienda se retirarán tus permisos, se borrarán tus cuentas, movimientos y contacto, y no podrás volver a iniciar sesión. No se puede deshacer. Si quieres guardar algo, descárgalo antes.</p>
          : <p>Cuéntanos qué uso no quieres. Si es sobre un banco, puedes retirar ese permiso ahora mismo en Bancos.</p>}
        <label>{elimina ? 'Motivo (opcional)' : '¿A qué te opones?'}
          <textarea name="motivo" maxLength={500} rows={4} required={!elimina} />
        </label>
        {falla && <p className="falla" role="alert">{falla}</p>}
        <div className="acciones">
          <button type="submit" className={`boton ${elimina ? 'boton-peligro' : ''}`} disabled={crear.isPending}>Enviar solicitud</button>
          <button type="button" className="boton boton-claro" onClick={alCerrar}>Cancelar</button>
        </div>
      </form>
    </Dialogo>
  );
}
