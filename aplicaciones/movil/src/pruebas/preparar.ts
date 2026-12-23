/** Piezas del teléfono que no existen al probar: el llavero, las notificaciones y el navegador del sistema. */
jest.mock('expo-secure-store', () => {
  const llavero = new Map<string, string>();
  return {
    WHEN_UNLOCKED_THIS_DEVICE_ONLY: 6,
    getItemAsync: jest.fn(async (c: string) => llavero.get(c) ?? null),
    setItemAsync: jest.fn(async (c: string, v: string) => void llavero.set(c, v)),
    deleteItemAsync: jest.fn(async (c: string) => void llavero.delete(c)),
  };
});

jest.mock('expo-notifications', () => ({
  AndroidImportance: { HIGH: 6 },
  setNotificationHandler: jest.fn(),
  setNotificationChannelAsync: jest.fn(),
  requestPermissionsAsync: jest.fn(async () => ({ granted: true })),
  getExpoPushTokenAsync: jest.fn(),
  scheduleNotificationAsync: jest.fn(async () => 'aviso'),
}));

jest.mock('expo-auth-session', () => ({
  makeRedirectUri: () => 'fintechmulticuenta://sesion',
  AuthRequest: class {
    codeVerifier = 'verificador';
    promptAsync = jest.fn(async () => ({ type: 'success', params: { code: 'codigo' } }));
  },
}));

jest.mock('expo-crypto', () => ({ randomUUID: () => '00000000-0000-4000-8000-000000000000' }));
jest.mock('expo-router', () => ({ useRouter: () => ({ push: jest.fn(), navigate: jest.fn(), back: jest.fn(), dismissTo: jest.fn() }), useLocalSearchParams: () => ({}) }));
