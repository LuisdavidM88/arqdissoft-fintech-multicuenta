import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { act, render, waitFor } from '@testing-library/react-native';
import * as Notifications from 'expo-notifications';
import { activarAvisos, leerRegistro } from '../avisos/telefono';
import { useMostrarNuevas } from '../avisos/useAvisosTelefono';
import { alerta, simularServidor } from './servidor';

jest.mock('../sesion/ProveedorSesion', () => ({ useTitular: () => ({ id: 't1', nombre: 'Ana', correo: 'ana@correo.ec', esCliente: true }) }));

const Aplicacion = () => { useMostrarNuevas(); return null; };

/** Cada apertura empieza sin nada en memoria: solo queda lo guardado en el teléfono. */
async function abrir() {
  const consultas = new QueryClient({ defaultOptions: { queries: { retry: false, gcTime: Infinity } } });
  const pantalla = await render(<QueryClientProvider client={consultas}><Aplicacion /></QueryClientProvider>);
  await waitFor(() => {
    expect(consultas.getQueryState(['telefono', 't1'])?.status).toBe('success');
    expect(consultas.getQueryState(['alertas'])?.status).toBe('success');
  });
  // Deja pasar lo que la pantalla hace con las alertas que acaban de llegar
  await act(() => new Promise<void>((listo) => { setTimeout(listo, 100); }));
  return async () => { await pantalla.unmount(); consultas.clear(); };
}

it('avisa una vez de cada alerta aunque la aplicación se cierre y se vuelva a abrir', async () => {
  const futura = (minutos: number) => new Date(Date.now() + minutos * 60_000).toISOString();
  let lista = [alerta({ id: 'primera', creadaEn: futura(1) })];
  simularServidor({ 'POST /v1/alertas/dispositivos': () => ({ estado: 201 }), 'GET /v1/alertas': () => ({ cuerpo: lista }) });
  const avisos = jest.mocked(Notifications.scheduleNotificationAsync);
  avisos.mockClear();
  await activarAvisos('t1');

  const cerrar = await abrir();
  await waitFor(async () => expect((await leerRegistro('t1'))?.mostradaHasta).toBe(lista[0].creadaEn));
  expect(avisos).toHaveBeenCalledTimes(1);
  await cerrar();

  const cerrarOtraVez = await abrir();
  expect(avisos).toHaveBeenCalledTimes(1);
  await cerrarOtraVez();

  lista = [...lista, alerta({ id: 'segunda', creadaEn: futura(2) })];
  await (await abrir())();
  expect(avisos).toHaveBeenCalledTimes(2);
});
