package ec.udla.fintech.cuentas.api;

import java.util.UUID;

/**
 * Identidad del usuario. El API Gateway valida el token OIDC y reenvía el identificador del titular en la
 * cabecera X-Titular-Id; el servicio no es accesible desde fuera de la red interna.
 */
final class Titular {

    static final String CABECERA = "X-Titular-Id";
    static final String IDEMPOTENCIA = "Idempotency-Key";

    private Titular() {
    }

    static UUID desde(String cabecera) {
        if (cabecera == null || cabecera.isBlank()) {
            throw new NoAutenticadoException();
        }
        try {
            return UUID.fromString(cabecera.trim());
        } catch (IllegalArgumentException e) {
            throw new NoAutenticadoException();
        }
    }

    static class NoAutenticadoException extends RuntimeException {
        NoAutenticadoException() {
            super("Falta la identidad del titular");
        }
    }
}
