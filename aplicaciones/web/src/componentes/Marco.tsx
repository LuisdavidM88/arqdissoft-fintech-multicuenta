import { NavLink, Outlet, useLocation } from 'react-router';
import { useEffect, useRef } from 'react';
import { useAlertas } from '../api/consultas';
import { cerrarSesion } from '../sesion/administrador';
import type { Sesion } from '../sesion/useSesion';

export function Marca() {
  return (
    <span className="marca">
      <svg viewBox="0 0 28 24" aria-hidden="true">
        <path d="M2 2h11v20H2zM15 2h11v20H15z" />
        <path className="marca-renglon" d="M5 8h5M5 12h5M18 8h5M18 16h5" />
        <path className="marca-resaltado" d="M17 12h7" />
      </svg>
      Multicuenta
    </span>
  );
}

function PorRevisar() {
  const { data = [] } = useAlertas();
  const cuantas = data.filter((a) => !a.leida).length;
  return cuantas ? <span className="cuenta-alertas">{cuantas}<span className="solo-lector"> sin leer</span></span> : null;
}

export function Marco({ sesion }: { sesion: Sesion }) {
  const { pathname } = useLocation();
  const contenido = useRef<HTMLElement>(null);
  const primera = useRef(true);
  useEffect(() => {
    // Al cambiar de página, el lector de pantalla y el teclado empiezan por el contenido nuevo
    if (primera.current) {
      primera.current = false;
      return;
    }
    window.scrollTo(0, 0);
    contenido.current?.focus({ preventScroll: true });
  }, [pathname]);
  return (
    <div className="marco">
      <a className="saltar" href="#contenido">Ir al contenido</a>
      <header className="lomo">
        <Marca />
        <nav aria-label="Principal">
          {sesion.esCliente && (
            <>
              <NavLink to="/" end>Libreta</NavLink>
              <NavLink to="/movimientos">Movimientos</NavLink>
              <NavLink to="/alertas">Alertas <PorRevisar /></NavLink>
              <NavLink to="/bancos">Bancos</NavLink>
              <NavLink to="/mis-datos">Mis datos</NavLink>
            </>
          )}
          {sesion.esSoporte && (
            <>
              <NavLink to="/soporte/solicitudes">Solicitudes</NavLink>
              <NavLink to="/soporte/auditoria">Auditoría</NavLink>
            </>
          )}
        </nav>
        <div className="lomo-usuario">
          <span>{sesion.nombre}{sesion.esSoporte && <small>Analista de soporte</small>}</span>
          <button type="button" onClick={() => void cerrarSesion()}>Cerrar sesión</button>
        </div>
      </header>
      <main id="contenido" ref={contenido} tabIndex={-1}><Outlet /></main>
    </div>
  );
}
