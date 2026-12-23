declare global {
  interface Window {
    CONFIGURACION?: { urlApi: string };
  }
}

export const URL_API = window.CONFIGURACION?.urlApi ?? 'http://localhost:8080';
