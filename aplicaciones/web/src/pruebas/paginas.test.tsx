import { QueryClientProvider } from '@tanstack/react-query';
import { cleanup, render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { MemoryRouter } from 'react-router';
import { Aplicacion } from '../Aplicacion';
import { crearClienteConsultas } from '../api/consultas';
import { Avisos } from '../componentes/Avisos';
import { API, alerta, cuenta, noDisponible, permiso, servidor, todoFunciona } from './servidor';

const usuario = vi.hoisted(() => ({ actual: null as null | { profile: unknown } }));
vi.mock('react-oidc-context', () => ({ useAuth: () => ({ user: usuario.actual, isLoading: false }) }));
vi.mock('../sesion/administrador', () => ({ iniciarSesion: vi.fn(async () => {}), crearCuenta: vi.fn(async () => {}), cerrarSesion: vi.fn(async () => {}) }));
const { iniciarSesion } = await import('../sesion/administrador');

const entrarComo = (rol: 'cliente' | 'soporte') => {
  usuario.actual = { profile: { sub: 't1', given_name: 'Ana', family_name: 'Cliente', email: 'ana@correo.ec', realm_access: { roles: [rol] } } };
};
const abrir = (ruta = '/') => render(
  <QueryClientProvider client={crearClienteConsultas()}>
    <MemoryRouter initialEntries={[ruta]}><Avisos><Aplicacion /></Avisos></MemoryRouter>
  </QueryClientProvider>,
);

beforeEach(() => { entrarComo('cliente'); servidor.use(...todoFunciona()); });
afterEach(() => { vi.useRealTimers(); });

describe('sesión y roles', () => {
  it('sin sesión muestra la entrada y vuelve a la página pedida', async () => {
    usuario.actual = null;
    abrir('/movimientos?banco=BANCO_B');
    await userEvent.click(screen.getByRole('button', { name: 'Iniciar sesión' }));
    expect(iniciarSesion).toHaveBeenCalledWith('/movimientos?banco=BANCO_B');
  });

  it('el analista de soporte solo ve lo suyo', async () => {
    entrarComo('soporte');
    abrir('/bancos');
    expect(await screen.findByRole('heading', { name: 'Solicitudes de los titulares' })).toBeInTheDocument();
    expect(screen.queryByRole('link', { name: 'Libreta' })).not.toBeInTheDocument();
  });

  it('el cliente no puede abrir las páginas de soporte', async () => {
    abrir('/soporte/auditoria');
    expect(await screen.findByText('Tienes en total')).toBeInTheDocument();
  });
});

describe('libreta', () => {
  it('muestra el saldo, resalta lo inusual y ordena los gastos de mayor a menor', async () => {
    vi.setSystemTime('2027-01-05T15:00:00Z');
    abrir();
    expect(await screen.findByText('Por revisar: El monto supera 65 veces tu promedio')).toBeInTheDocument();
    expect(screen.getAllByText('$1.380,77').length).toBe(2);
    const barras = (await screen.findByText('Compras')).closest('ul')!;
    expect(within(barras).getAllByRole('listitem').map((li) => li.textContent)).toEqual(['Compras$75,00', 'Salud$25,00']);
    // Ya es enero, pero el último movimiento es de diciembre: se abre el mes que tiene algo que mostrar
    expect(screen.getByRole('combobox', { name: 'Mes' })).toHaveValue('2026-12');
  });

  it('lo que falta revisar se avisa junto al total y, una vez visto, queda sin confirmar', async () => {
    abrir();
    expect(await screen.findByRole('link', { name: 'Tienes 1 movimiento por revisar Tecno Import, $1.850,00 en el Banco A Revisar' })).toHaveAttribute('href', '/alertas');
    cleanup();
    servidor.use(http.get(`${API}/v1/alertas`, () => HttpResponse.json([alerta({ leida: true })])));
    abrir();
    expect(await screen.findByText('Sin confirmar: El monto supera 65 veces tu promedio')).toBeInTheDocument();
    expect(screen.queryByText(/por revisar$/)).not.toBeInTheDocument();
  });

  it('deja de resaltar lo que el titular ya reconoció', async () => {
    servidor.use(http.get(`${API}/v1/alertas`, () => HttpResponse.json([alerta({ reconocida: true, leida: true })])));
    abrir();
    expect(await screen.findByText('Tecno Import')).toBeInTheDocument();
    await waitFor(() => expect(screen.queryByText(/Por revisar/)).not.toBeInTheDocument());
  });

  it('si cae el servicio de recomendaciones lo demás sigue en pantalla', async () => {
    servidor.use(http.get(`${API}/v1/tablero/recomendaciones`, noDisponible), http.get(`${API}/v1/tablero/gastos`, noDisponible));
    abrir();
    expect(await screen.findByText('Hubo un problema al cargar las recomendaciones.')).toBeInTheDocument();
    expect(screen.getByText('Tienes en total')).toBeInTheDocument();
    expect(screen.getByText('Tecno Import')).toBeInTheDocument();
  });

  it('avisa si un banco no respondió y de cuándo es el saldo', async () => {
    servidor.use(
      http.get(`${API}/v1/cuentas`, () => HttpResponse.json({ saldoConsolidado: { monto: 5, moneda: 'USD' }, cuentas: [cuenta({ esReciente: false, fuenteSaldo: 'CACHE' })] })),
      http.post(`${API}/v1/sincronizaciones`, () => HttpResponse.json({ id: 's', estado: 'PARCIAL', bancos: [
        { bancoId: 'BANCO_A', estado: 'BANCO_NO_DISPONIBLE', movimientosNuevos: 0 }, { bancoId: 'BANCO_C', estado: 'COMPLETADA', movimientosNuevos: 7 }] }, { status: 202 })),
    );
    abrir();
    expect(await screen.findByText(/El banco no responde. Saldo de las 21:00 del 22 dic 2026/)).toBeInTheDocument();
    await userEvent.click(screen.getByRole('button', { name: 'Actualizar movimientos' }));
    expect(await screen.findByText('7 movimientos nuevos. No respondió: Banco A. Intenta más tarde.')).toBeInTheDocument();
  });
});

describe('permisos', () => {
  it('al conectar un banco solo viene marcado lo indispensable', async () => {
    abrir('/bancos/conectar');
    expect(await screen.findByRole('checkbox', { name: /Ver saldos/ })).toBeChecked();
    expect(screen.getByRole('checkbox', { name: /Recomendarte/ })).not.toBeChecked();
    expect(screen.getByRole('checkbox', { name: /Avisarte/ })).not.toBeChecked();
    expect(screen.getByRole('checkbox', { name: /Autorizo/ })).not.toBeChecked();
  });

  it('retirar un permiso explica qué se borra y pide confirmación', async () => {
    const retirados: unknown[] = [];
    servidor.use(http.delete(`${API}/v1/consentimientos/:id`, ({ params }) => { retirados.push(params.id); return HttpResponse.json(permiso({ estado: 'REVOCADO' }), { status: 202 }); }));
    abrir('/bancos');
    await userEvent.click(await screen.findByRole('button', { name: 'Retirar permiso: Ver saldos y movimientos, Banco A' }));
    expect(screen.getByText(/Se desvinculan tus cuentas de este banco y se borran sus movimientos/)).toBeInTheDocument();
    expect(retirados).toEqual([]);
    await userEvent.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Retirar permiso' }));
    await waitFor(() => expect(retirados).toEqual(['p1']));
  });
});

describe('alertas y derechos del titular', () => {
  it('reconocer un movimiento lo marca como propio y leído', async () => {
    let cambio: unknown;
    servidor.use(http.patch(`${API}/v1/alertas/a1`, async ({ request }) => { cambio = await request.json(); return HttpResponse.json(alerta({ reconocida: true, leida: true })); }));
    abrir('/alertas');
    await userEvent.click(await screen.findByRole('button', { name: 'Es mío' }));
    await waitFor(() => expect(cambio).toEqual({ leida: true, reconocida: true }));
  });

  it('si un movimiento no es suyo, le dice que llame al banco y puede corregirse', async () => {
    const cambios: unknown[] = [];
    servidor.use(http.patch(`${API}/v1/alertas/a1`, async ({ request }) => { cambios.push(await request.json()); return HttpResponse.json(alerta({ leida: true })); }));
    abrir('/alertas');
    await userEvent.click(await screen.findByRole('button', { name: 'No lo reconozco' }));
    expect(screen.getByText('Marcaste que no lo reconoces')).toBeInTheDocument();
    expect(screen.getByText(/pide bloquear la cuenta/)).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Es mío' })).not.toBeInTheDocument();
    await waitFor(() => expect(cambios).toEqual([{ leida: true }]));
    await userEvent.click(screen.getByRole('button', { name: 'Me equivoqué, sí es mío' }));
    await waitFor(() => expect(cambios).toEqual([{ leida: true }, { leida: true, reconocida: true }]));
  });

  it('una alerta vista y sin respuesta se puede responder después', async () => {
    servidor.use(http.get(`${API}/v1/alertas`, () => HttpResponse.json([alerta({ leida: true })])));
    abrir('/alertas');
    expect(await screen.findByText('La viste, pero no confirmaste que sea tuyo')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Es mío' })).toBeEnabled();
  });

  it('pedir la eliminación advierte que no se puede deshacer', async () => {
    let cuerpo: unknown;
    servidor.use(http.post(`${API}/v1/titular/solicitudes`, async ({ request }) => { cuerpo = await request.json(); return HttpResponse.json({}, { status: 202 }); }));
    abrir('/mis-datos');
    await userEvent.click(await screen.findByRole('button', { name: 'Eliminar mi cuenta y mis datos' }));
    expect(screen.getByText(/no podrás volver a iniciar sesión. No se puede deshacer/)).toBeInTheDocument();
    await userEvent.click(screen.getByRole('button', { name: 'Enviar solicitud' }));
    expect(await screen.findByText('Solicitud enviada.')).toBeInTheDocument();
    expect(cuerpo).toEqual({ tipo: 'ELIMINACION' });
  });
});
