import { http, HttpResponse } from 'msw';
import { ErrorApi, pedir, usarCredenciales } from '../api/cliente';
import { API, servidor } from './servidor';

const error = (estado: number, codigo: string, cabeceras = {}) =>
  HttpResponse.json({ codigo, mensaje: `Mensaje de ${codigo}`, status: estado, ruta: '/', fecha: '' }, { status: estado, headers: cabeceras });

it('envía el token y no manda filtros vacíos', async () => {
  let vista: Request | undefined;
  servidor.use(http.get(`${API}/v1/movimientos`, ({ request }) => { vista = request; return HttpResponse.json({}); }));
  await pedir('/v1/movimientos', { consulta: { pagina: 1, bancoId: undefined, tipo: '' } });
  expect(vista?.headers.get('Authorization')).toBe('Bearer token-1');
  expect(new URL(vista!.url).search).toBe('?pagina=1');
});

it('si el token venció lo renueva una vez y repite la petición', async () => {
  const usados: (string | null)[] = [];
  usarCredenciales({ token: async () => 'vencido', renovar: async () => 'nuevo', alVencer: () => { throw new Error('no debía cerrar la sesión'); } });
  servidor.use(http.get(`${API}/v1/cuentas`, ({ request }) => {
    usados.push(request.headers.get('Authorization'));
    return usados.length === 1 ? error(401, 'NO_AUTENTICADO') : HttpResponse.json({ cuentas: [] });
  }));
  await expect(pedir('/v1/cuentas')).resolves.toEqual({ cuentas: [] });
  expect(usados).toEqual(['Bearer vencido', 'Bearer nuevo']);
});

it('si no se puede renovar cierra la sesión', async () => {
  const alVencer = vi.fn();
  usarCredenciales({ token: async () => 'vencido', renovar: async () => null, alVencer });
  servidor.use(http.get(`${API}/v1/cuentas`, () => error(401, 'NO_AUTENTICADO')));
  await expect(pedir('/v1/cuentas')).rejects.toMatchObject({ estado: 401 });
  expect(alVencer).toHaveBeenCalledOnce();
});

it('traduce los errores del contrato y sabe cuáles son pasajeros', async () => {
  servidor.use(
    http.post(`${API}/v1/sincronizaciones`, () => error(429, 'LIMITE_SUPERADO', { 'Retry-After': '3' })),
    http.post(`${API}/v1/cuentas`, () => error(409, 'CUENTA_YA_VINCULADA')),
    http.get(`${API}/v1/cuentas`, () => HttpResponse.error()),
    http.get(`${API}/v1/alertas`, () => new HttpResponse('<html>', { status: 502 })),
  );
  await expect(pedir('/v1/sincronizaciones', { metodo: 'POST' })).rejects.toMatchObject({ codigo: 'LIMITE_SUPERADO', esperarSegundos: 3, esPasajero: true });
  await expect(pedir('/v1/cuentas', { metodo: 'POST' })).rejects.toMatchObject({ message: 'Mensaje de CUENTA_YA_VINCULADA', esPasajero: false });
  await expect(pedir('/v1/cuentas')).rejects.toMatchObject({ codigo: 'SIN_CONEXION', esPasajero: true });
  await expect(pedir('/v1/alertas')).rejects.toBeInstanceOf(ErrorApi);
});
