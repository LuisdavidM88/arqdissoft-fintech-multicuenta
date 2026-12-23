import '@testing-library/jest-dom/vitest';
import { cleanup } from '@testing-library/react';
import { usarCredenciales } from '../api/cliente';
import { servidor } from './servidor';

// jsdom no implementa la ventana modal nativa
HTMLDialogElement.prototype.showModal = function abrir() { this.setAttribute('open', ''); };
HTMLDialogElement.prototype.close = function cerrar() { this.removeAttribute('open'); };
window.scrollTo = () => {};

beforeAll(() => servidor.listen({ onUnhandledFrame: 'error' }));
beforeEach(() => usarCredenciales({ token: async () => 'token-1', renovar: async () => null, alVencer: () => {} }));
afterEach(() => { cleanup(); servidor.resetHandlers(); localStorage.clear(); });
afterAll(() => servidor.close());
