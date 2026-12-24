import { QueryClient, useInfiniteQuery, useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { randomUUID } from 'expo-crypto';
import { ErrorApi, pedir } from './cliente';
import type {
  Alerta, BancoId, Consentimiento, DatosTitular, GastosMes, PaginaMovimientos, Recomendacion,
  RegistroAuditoria, Regla, ReglaCrear, ResumenCuentas, Sincronizacion, Solicitud,
} from './tipos';
import { hoy } from '../textos';

export function crearClienteConsultas() {
  return new QueryClient({
    defaultOptions: {
      queries: {
        staleTime: 15_000,
        retry: (intentos, error) => intentos < 2 && error instanceof ErrorApi && error.esPasajero,
        retryDelay: (_, error) => ((error instanceof ErrorApi && error.estado === 429 && error.esperarSegundos) || 1) * 1000,
      },
    },
  });
}

/** Lo que cambia cuando se conecta, sincroniza o retira un banco. */
const DATOS_DE_BANCOS = ['cuentas', 'movimientos', 'consentimientos', 'alertas', 'recomendaciones', 'gastos'];

/** Los demás servicios se enteran por eventos: se vuelve a consultar en seguida y otra vez unos segundos después. */
export function useRefrescarBancos() {
  const consultas = useQueryClient();
  return () => {
    const refrescar = () => DATOS_DE_BANCOS.forEach((clave) => void consultas.invalidateQueries({ queryKey: [clave] }));
    refrescar();
    [2_500, 6_000].forEach((espera) => setTimeout(refrescar, espera));
  };
}

export const useCuentas = () =>
  useQuery({ queryKey: ['cuentas'], queryFn: () => pedir<ResumenCuentas>('/v1/cuentas') });

export interface FiltroMovimientos {
  bancoId?: BancoId;
  tipo?: 'DEBITO' | 'CREDITO';
}

const pedirMovimientos = (consulta: FiltroMovimientos & { pagina: number; tamanoPagina: number }) =>
  pedir<PaginaMovimientos>('/v1/movimientos', { consulta: { ...consulta } });

/** Los que caben en la libreta. */
export const RECIENTES = 6;

export const useUltimosMovimientos = (cuantos: number) =>
  useQuery({
    queryKey: ['movimientos', 'ultimos', cuantos],
    queryFn: () => pedirMovimientos({ pagina: 1, tamanoPagina: cuantos }),
  });

/** Trae la página siguiente al llegar al final de la lista. */
export const useMovimientos = (filtro: FiltroMovimientos) =>
  useInfiniteQuery({
    queryKey: ['movimientos', 'todos', filtro],
    queryFn: ({ pageParam }) => pedirMovimientos({ ...filtro, pagina: pageParam, tamanoPagina: 30 }),
    initialPageParam: 1,
    getNextPageParam: (ultima) => (ultima.pagina * ultima.tamanoPagina < ultima.total ? ultima.pagina + 1 : undefined),
  });

export function useSincronizar() {
  const refrescar = useRefrescarBancos();
  return useMutation({
    mutationFn: () => pedir<Sincronizacion>('/v1/sincronizaciones', { metodo: 'POST', cuerpo: {}, llave: randomUUID() }),
    onSuccess: refrescar,
  });
}

export function useDesvincular() {
  const refrescar = useRefrescarBancos();
  return useMutation({
    mutationFn: (cuentaId: string) => pedir<void>(`/v1/cuentas/${cuentaId}`, { metodo: 'DELETE' }),
    onSuccess: refrescar,
  });
}

export const useConsentimientos = () =>
  useQuery({
    queryKey: ['consentimientos'],
    queryFn: () => pedir<Consentimiento[]>('/v1/consentimientos', { consulta: { tamanoPagina: 100 } }),
  });

export function useRetirarPermiso() {
  const refrescar = useRefrescarBancos();
  return useMutation({
    mutationFn: (id: string) => pedir<Consentimiento>(`/v1/consentimientos/${id}`, { metodo: 'DELETE' }),
    onSuccess: refrescar,
  });
}

export const useAlertas = () =>
  useQuery({
    queryKey: ['alertas'],
    queryFn: () => pedir<Alerta[]>('/v1/alertas', { consulta: { tamanoPagina: 100 } }),
    refetchInterval: 30_000,
  });

export function useCambiarAlerta() {
  const consultas = useQueryClient();
  return useMutation({
    mutationFn: ({ id, ...cambio }: { id: string; leida?: boolean; reconocida?: boolean }) =>
      pedir<Alerta>(`/v1/alertas/${id}`, { metodo: 'PATCH', cuerpo: cambio }),
    onSuccess: () => consultas.invalidateQueries({ queryKey: ['alertas'] }),
  });
}

export const useReglas = () => useQuery({ queryKey: ['reglas'], queryFn: () => pedir<Regla[]>('/v1/reglas') });

export function useGuardarRegla() {
  const consultas = useQueryClient();
  return useMutation({
    mutationFn: ({ id, regla }: { id?: string; regla: ReglaCrear }) =>
      id
        ? pedir<Regla>(`/v1/reglas/${id}`, { metodo: 'PUT', cuerpo: regla })
        : pedir<Regla>('/v1/reglas', { metodo: 'POST', cuerpo: regla }),
    onSuccess: () => consultas.invalidateQueries({ queryKey: ['reglas'] }),
  });
}

export function useBorrarRegla() {
  const consultas = useQueryClient();
  return useMutation({
    mutationFn: (id: string) => pedir<void>(`/v1/reglas/${id}`, { metodo: 'DELETE' }),
    onSuccess: () => consultas.invalidateQueries({ queryKey: ['reglas'] }),
  });
}

export const useRecomendaciones = () =>
  useQuery({ queryKey: ['recomendaciones'], queryFn: () => pedir<Recomendacion[]>('/v1/tablero/recomendaciones') });

export function useResponderRecomendacion() {
  const consultas = useQueryClient();
  return useMutation({
    mutationFn: ({ id, estado }: { id: string; estado: 'ACEPTADA' | 'DESCARTADA' }) =>
      pedir<Recomendacion>(`/v1/tablero/recomendaciones/${id}`, { metodo: 'PATCH', cuerpo: { estado } }),
    onSuccess: () => consultas.invalidateQueries({ queryKey: ['recomendaciones'] }),
  });
}

/** Mes del último movimiento: los primeros días de un mes nuevo todavía no hay gastos que mostrar. Sin valor mientras carga. */
export function useUltimoMes(): string | undefined {
  const { data, isPending, failureCount } = useUltimosMovimientos(RECIENTES);
  if (isPending && failureCount === 0) return undefined;
  const ultimo = data?.elementos[0];
  return hoy(ultimo && new Date(ultimo.fecha)).slice(0, 7);
}

export const useGastos = (mes: string | undefined) =>
  useQuery({
    queryKey: ['gastos', mes],
    queryFn: () => pedir<GastosMes>('/v1/tablero/gastos', { consulta: { mes } }),
    enabled: mes !== undefined,
    placeholderData: (anterior) => anterior,
  });

/** Cada consulta queda en la auditoría del titular, por eso no se repite sola. */
export const useDatosTitular = () =>
  useQuery({
    queryKey: ['titular'],
    queryFn: () => pedir<DatosTitular>('/v1/titular/datos'),
    staleTime: Infinity,
    refetchOnWindowFocus: false,
  });

export function useRectificar() {
  const consultas = useQueryClient();
  return useMutation({
    mutationFn: (cambio: { nombre?: string; correo?: string; telefono?: string }) =>
      pedir<DatosTitular>('/v1/titular/datos', { metodo: 'PATCH', cuerpo: cambio }),
    onSuccess: (datos) => {
      consultas.setQueryData(['titular'], datos);
      void consultas.invalidateQueries({ queryKey: ['auditoria'] });
    },
  });
}

export const useSolicitudes = () =>
  useQuery({
    queryKey: ['solicitudes'],
    queryFn: () => pedir<Solicitud[]>('/v1/titular/solicitudes', { consulta: { tamanoPagina: 100 } }),
  });

export function useCrearSolicitud() {
  const consultas = useQueryClient();
  return useMutation({
    mutationFn: ({ llave, ...cuerpo }: { tipo: Solicitud['tipo']; motivo?: string; llave: string }) =>
      pedir<Solicitud>('/v1/titular/solicitudes', { metodo: 'POST', cuerpo, llave }),
    onSuccess: () => consultas.invalidateQueries({ queryKey: ['solicitudes'] }),
  });
}

export const useAuditoria = () =>
  useQuery({
    queryKey: ['auditoria'],
    queryFn: () => pedir<RegistroAuditoria[]>('/v1/titular/auditoria', { consulta: { tamanoPagina: 30 } }),
    refetchOnWindowFocus: false,
  });
