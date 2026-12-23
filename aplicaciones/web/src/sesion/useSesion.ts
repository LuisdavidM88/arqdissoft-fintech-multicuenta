import { useAuth } from 'react-oidc-context';

export interface Sesion {
  id: string;
  nombre: string;
  correo: string;
  esCliente: boolean;
  esSoporte: boolean;
}

interface Perfil {
  sub: string;
  name?: string;
  given_name?: string;
  family_name?: string;
  email?: string;
  realm_access?: { roles?: string[] };
}

/** Usuario actual a partir del token de identidad, o null si no hay sesión. */
export function useSesion(): Sesion | null {
  const auth = useAuth();
  if (!auth.user) {
    return null;
  }
  const perfil = auth.user.profile as unknown as Perfil;
  const roles = perfil.realm_access?.roles ?? [];
  return {
    id: perfil.sub,
    nombre: perfil.name ?? [perfil.given_name, perfil.family_name].filter(Boolean).join(' '),
    correo: perfil.email ?? '',
    esCliente: roles.includes('cliente'),
    esSoporte: roles.includes('soporte'),
  };
}
