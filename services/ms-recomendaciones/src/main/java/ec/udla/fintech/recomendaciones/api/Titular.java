package ec.udla.fintech.recomendaciones.api;

import java.util.UUID;

/** Identificador del titular que el API Gateway reenvía en X-Titular-Id después de validar el token. */
final class Titular {

    static final String CABECERA = "X-Titular-Id";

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
            super("Falta la identidad del usuario");
        }
    }
}
