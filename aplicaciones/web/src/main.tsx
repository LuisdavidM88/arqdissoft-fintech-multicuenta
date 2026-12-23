import '@fontsource-variable/atkinson-hyperlegible-next/wght.css';
import '@fontsource/zilla-slab/latin-600.css';
import './estilos/base.css';
import './estilos/partes.css';

import { QueryClientProvider } from '@tanstack/react-query';
import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
import { AuthProvider } from 'react-oidc-context';
import { BrowserRouter } from 'react-router';
import { crearClienteConsultas } from './api/consultas';
import { Aplicacion } from './Aplicacion';
import { Avisos } from './componentes/Avisos';
import { administrador, arrancar } from './sesion/administrador';

// Si hay que volver a Keycloak no se dibuja nada: la página está por cambiar
if ((await arrancar()) === 'listo') {
  createRoot(document.getElementById('raiz')!).render(
    <StrictMode>
      <AuthProvider userManager={administrador} skipSigninCallback>
        <QueryClientProvider client={crearClienteConsultas()}>
          <BrowserRouter>
            <Avisos><Aplicacion /></Avisos>
          </BrowserRouter>
        </QueryClientProvider>
      </AuthProvider>
    </StrictMode>,
  );
}
