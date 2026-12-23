import * as Notifications from 'expo-notifications';
import { activarAvisos, leerRegistro, mostrarAlerta, recordarMostrada } from '../avisos/telefono';
import { porMostrar } from '../avisos/useAvisosTelefono';
import { alerta, fallo, simularServidor } from './servidor';

const RUTA = 'POST /v1/alertas/dispositivos';

it('sin permiso del titular no registra el teléfono', async () => {
  const { peticiones } = simularServidor({});
  jest.mocked(Notifications.requestPermissionsAsync).mockResolvedValueOnce({ granted: false } as never);
  await expect(activarAvisos('t1')).resolves.toBeNull();
  expect(peticiones).toHaveLength(0);
});

it('registra el teléfono una vez y lo recuerda solo para ese titular', async () => {
  const { a } = simularServidor({ [RUTA]: () => ({ estado: 201, cuerpo: {} }) });
  await activarAvisos('t1');
  expect(JSON.parse(a('/v1/alertas/dispositivos')[0].cuerpo)).toEqual({ plataforma: 'ios', tokenPush: expect.stringMatching(/^ExponentPushToken\[local-/) });
  await expect(leerRegistro('t1')).resolves.toMatchObject({ titularId: 't1' });
  await expect(leerRegistro('t2')).resolves.toBeNull();
});

it('si el servicio ya conocía el teléfono, queda activado igual; con otro error no', async () => {
  simularServidor({ [RUTA]: () => fallo(409, 'DISPOSITIVO_YA_REGISTRADO') });
  await expect(activarAvisos('t3')).resolves.toMatchObject({ titularId: 't3' });
  simularServidor({ [RUTA]: () => fallo(503, 'SERVICIO_NO_DISPONIBLE') });
  await expect(activarAvisos('t4')).rejects.toMatchObject({ estado: 503 });
  await expect(leerRegistro('t4')).resolves.toBeNull();
});

it('muestra solo las alertas nuevas, sin leer y una sola vez', () => {
  const lista = [
    alerta({ id: 'vieja', creadaEn: '2026-12-01T00:00:00Z' }), alerta({ id: 'leida', creadaEn: '2026-12-23T00:00:00Z', leida: true }),
    alerta({ id: 'mostrada', creadaEn: '2026-12-23T00:00:00Z' }), alerta({ id: 'nueva', creadaEn: '2026-12-23T00:00:00Z' }),
  ];
  expect(porMostrar(lista, '2026-12-22T00:00:00Z', new Set(['mostrada'])).map((a) => a.id)).toEqual(['nueva']);
});

it('al volver a abrir la aplicación no repite una alerta ya mostrada', async () => {
  simularServidor({ [RUTA]: () => ({ estado: 201, cuerpo: {} }) });
  await activarAvisos('t5');
  await recordarMostrada('t5', '2026-12-23T10:00:00Z');
  const { mostradaHasta } = (await leerRegistro('t5'))!;
  const lista = [alerta({ id: 'mostrada', creadaEn: '2026-12-23T10:00:00Z' }), alerta({ id: 'nueva', creadaEn: '2026-12-23T10:05:00Z' })];
  expect(porMostrar(lista, mostradaHasta!, new Set()).map((a) => a.id)).toEqual(['nueva']);
});

it('el aviso dice qué revisar', async () => {
  await mostrarAlerta(alerta());
  expect(jest.mocked(Notifications.scheduleNotificationAsync).mock.lastCall![0].content).toMatchObject({
    title: 'Movimiento por revisar', body: 'Tecno Import: $1.850,00. El monto supera 65 veces tu promedio.',
  });
});
