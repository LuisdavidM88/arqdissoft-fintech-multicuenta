import { useQueryClient } from '@tanstack/react-query';
import { useEffect } from 'react';
import { useAuth } from 'react-oidc-context';
import { Navigate, Route, Routes, useLocation } from 'react-router';
import { Marco } from './componentes/Marco';
import { Alertas } from './paginas/Alertas';
import { Bancos } from './paginas/Bancos';
import { ConectarBanco } from './paginas/ConectarBanco';
import { Entrada } from './paginas/Entrada';
import { Libreta } from './paginas/Libreta';
import { MisDatos } from './paginas/MisDatos';
import { Movimientos } from './paginas/Movimientos';
import { Auditoria } from './paginas/soporte/Auditoria';
import { Solicitudes } from './paginas/soporte/Solicitudes';
import { useSesion } from './sesion/useSesion';

export function Aplicacion() {
  const auth = useAuth();
  const sesion = useSesion();
  const consultas = useQueryClient();
  const { pathname, search } = useLocation();
  const id = sesion?.id;
  useEffect(() => {
    // Los datos de una persona nunca quedan en memoria para la siguiente
    if (!id) consultas.clear();
  }, [id, consultas]);

  if (auth.isLoading) {
    return <p className="cargando" role="status">Abriendo…</p>;
  }
  if (!sesion) {
    return <Entrada ruta={pathname + search} />;
  }
  return (
    <Routes>
      <Route element={<Marco sesion={sesion} />}>
        {sesion.esCliente && (
          <>
            <Route index element={<Libreta sesion={sesion} />} />
            <Route path="movimientos" element={<Movimientos />} />
            <Route path="alertas" element={<Alertas />} />
            <Route path="bancos" element={<Bancos />} />
            <Route path="bancos/conectar" element={<ConectarBanco />} />
            <Route path="mis-datos" element={<MisDatos sesion={sesion} />} />
          </>
        )}
        {sesion.esSoporte && (
          <>
            <Route path="soporte/solicitudes" element={<Solicitudes />} />
            <Route path="soporte/auditoria" element={<Auditoria />} />
          </>
        )}
        <Route path="*" element={<Navigate to={sesion.esCliente ? '/' : '/soporte/solicitudes'} replace />} />
      </Route>
    </Routes>
  );
}
