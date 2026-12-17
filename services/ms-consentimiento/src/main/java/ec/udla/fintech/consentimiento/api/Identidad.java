package ec.udla.fintech.consentimiento.api;

import ec.udla.fintech.consentimiento.aplicacion.Usuario;
import ec.udla.fintech.consentimiento.dominio.Rol;

import java.util.UUID;

/**
 * Identidad del usuario. El API Gateway valida el token OIDC y reenvía el identificador en X-Titular-Id y el rol
 * en X-Rol (cliente o soporte); el servicio no es accesible desde fuera de la red interna.
 */
final class Identidad {

    static final String CABECERA_TITULAR = "X-Titular-Id";
    static final String CABECERA_ROL = "X-Rol";
    static final String CABECERA_IDEMPOTENCIA = "Idempotency-Key";

    private Identidad() {
    }

    static Usuario desde(String titular, String rol) {
        if (titular == null || titular.isBlank()) {
            throw new NoAutenticadoException();
        }
        UUID id;
        try {
            id = UUID.fromString(titular.trim());
        } catch (IllegalArgumentException e) {
            throw new NoAutenticadoException();
        }
        return new Usuario(id, "soporte".equalsIgnoreCase(rol == null ? "" : rol.trim()) ? Rol.SOPORTE : Rol.CLIENTE);
    }

    static UUID llave(String cabecera) {
        if (cabecera == null || cabecera.isBlank()) {
            return null;
        }
        try {
            return UUID.fromString(cabecera.trim());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Idempotency-Key debe ser un UUID");
        }
    }

    static class NoAutenticadoException extends RuntimeException {
        NoAutenticadoException() {
            super("Falta la identidad del usuario");
        }
    }
}
