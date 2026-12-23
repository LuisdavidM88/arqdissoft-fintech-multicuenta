import { QueryClientProvider } from '@tanstack/react-query';
import { configure, fireEvent, render, screen, waitFor } from '@testing-library/react-native';
import type { ReactNode } from 'react';
import { Alert } from 'react-native';
import Alertas from '../app/(pestanas)/alertas';
import Bancos from '../app/(pestanas)/bancos';
import Libreta from '../app/(pestanas)/index';
import Conectar from '../app/conectar';
import { crearClienteConsultas } from '../api/consultas';
import { Avisos } from '../componentes/Avisos';
import { alerta, fallo, permiso, simularServidor, todoFunciona } from './servidor';

jest.mock('react-native-safe-area-context', () => ({ useSafeAreaInsets: () => ({ top: 0, bottom: 0, left: 0, right: 0 }) }));
jest.mock('../sesion/ProveedorSesion', () => ({ useTitular: () => ({ id: 't1', nombre: 'Ana Núñez', correo: 'ana@correo.ec', esCliente: true }) }));

// En una computadora ocupada la primera pantalla tarda en cargar: se espera más antes de darla por fallida
configure({ asyncUtilTimeout: 20_000 });

const consultas = crearClienteConsultas();
afterEach(() => consultas.clear());
const mostrar = (pantalla: ReactNode) => render(<QueryClientProvider client={consultas}><Avisos>{pantalla}</Avisos></QueryClientProvider>);

it('la libreta suma los bancos y señala el movimiento por revisar', async () => {
  simularServidor(todoFunciona());
  await mostrar(<Libreta />);
  expect(await screen.findByText('Tienes en total')).toBeTruthy();
  expect(screen.getAllByText('$1.380,77')).toHaveLength(2);
  expect(await screen.findByLabelText(/Tecno Import, retiro de 1\.850,00 dólares, 14 dic\. Por revisar: El monto supera/)).toBeTruthy();
});

it('si cae un servicio, el resto de la libreta sigue', async () => {
  simularServidor({ ...todoFunciona(), 'GET /v1/tablero/recomendaciones': () => fallo(503, 'SERVICIO_NO_DISPONIBLE') });
  await mostrar(<Libreta />);
  expect(await screen.findByText(/Hubo un problema al cargar las recomendaciones/)).toBeTruthy();
  expect(await screen.findByText('Tecno Import')).toBeTruthy();
});

it('si un movimiento no es suyo, le dice que llame al banco y marca la alerta como leída', async () => {
  const { peticiones } = simularServidor({ ...todoFunciona(), 'PATCH /v1/alertas/a1': () => ({ cuerpo: alerta({ leida: true }) }) });
  await mostrar(<Alertas />);
  await fireEvent.press(await screen.findByRole('button', { name: 'No lo reconozco' }));
  expect(await screen.findByText(/Llama ahora a tu banco/)).toBeTruthy();
  await waitFor(() => expect(JSON.parse(peticiones.find((p) => p.metodo === 'PATCH')!.cuerpo)).toEqual({ leida: true }));
});

it('antes de retirar un permiso explica qué se borra y solo lo retira si se confirma', async () => {
  const { peticiones } = simularServidor({ ...todoFunciona(), 'DELETE /v1/consentimientos/p1': () => ({ cuerpo: permiso({ estado: 'REVOCADO' }) }) });
  const dialogo = jest.spyOn(Alert, 'alert').mockImplementation(() => {});
  await mostrar(<Bancos />);
  await fireEvent.press(await screen.findByRole('button', { name: 'Retirar permiso: Ver saldos y movimientos, Banco A' }));
  expect(dialogo.mock.lastCall![1]).toMatch(/se borran sus movimientos/);
  const retiros = () => peticiones.filter((p) => p.metodo === 'DELETE');
  expect(retiros()).toHaveLength(0);
  dialogo.mock.lastCall![2]!.find((b) => b.text === 'Retirar permiso')!.onPress!();
  await waitFor(() => expect(retiros()).toHaveLength(1));
});

it('para conectar un banco pide la autorización y solo trae marcado el permiso indispensable', async () => {
  const { peticiones } = simularServidor(todoFunciona());
  await mostrar(<Conectar />);
  const marcada = (nombre: RegExp) => screen.getByRole('checkbox', { name: nombre }).props.accessibilityState.checked;
  expect([marcada(/^Ver saldos/), marcada(/^Recomendarte/), marcada(/^Avisarte/), marcada(/^Autorizo/)]).toEqual([true, false, false, false]);
  await fireEvent.press(screen.getByRole('radio', { name: 'Banco A' }));
  await fireEvent.changeText(screen.getByLabelText('Número de cuenta'), '2200456789');
  await fireEvent.press(screen.getByRole('button', { name: 'Conectar banco' }));
  expect(screen.getByText('Marca la autorización para continuar.')).toBeTruthy();
  expect(peticiones.filter((p) => p.metodo === 'POST')).toHaveLength(0);
});
