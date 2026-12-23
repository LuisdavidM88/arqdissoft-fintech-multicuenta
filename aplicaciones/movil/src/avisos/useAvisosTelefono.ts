import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useEffect, useRef } from 'react';
import { useAlertas } from '../api/consultas';
import type { Alerta } from '../api/tipos';
import { useTitular } from '../sesion/ProveedorSesion';
import { activarAvisos, leerRegistro, mostrarAlerta, muestraElTelefono, recordarMostrada } from './telefono';

export function useAvisosTelefono() {
  const { id } = useTitular();
  const consultas = useQueryClient();
  const registro = useQuery({ queryKey: ['telefono', id], queryFn: () => leerRegistro(id), staleTime: Infinity });
  const activar = useMutation({
    mutationFn: () => activarAvisos(id),
    onSuccess: (nuevo) => consultas.setQueryData(['telefono', id], nuevo),
  });
  return { activos: Boolean(registro.data), desde: registro.data?.mostradaHasta ?? registro.data?.desde, activar };
}

/** Alertas sin leer que llegaron después de activar los avisos o de la última mostrada, y que no se mostraron en esta sesión. */
export const porMostrar = (alertas: Alerta[], desde: string, mostradas: Set<string>) =>
  alertas.filter((a) => !a.leida && Date.parse(a.creadaEn) > Date.parse(desde) && !mostradas.has(a.id));

/** Mientras el servicio de push sea el simulado, el teléfono muestra las alertas nuevas que encuentra al consultar. */
export function useMostrarNuevas() {
  const { id } = useTitular();
  const { desde } = useAvisosTelefono();
  const { data: alertas } = useAlertas();
  const mostradas = useRef(new Set<string>());
  useEffect(() => {
    if (!muestraElTelefono || !desde || !alertas) return;
    const nuevas = porMostrar(alertas, desde, mostradas.current);
    if (nuevas.length === 0) return;
    for (const alerta of nuevas) {
      mostradas.current.add(alerta.id);
      void mostrarAlerta(alerta);
    }
    const ultima = nuevas.reduce((a, b) => (Date.parse(b.creadaEn) > Date.parse(a.creadaEn) ? b : a));
    void recordarMostrada(id, ultima.creadaEn);
  }, [alertas, desde, id]);
}
