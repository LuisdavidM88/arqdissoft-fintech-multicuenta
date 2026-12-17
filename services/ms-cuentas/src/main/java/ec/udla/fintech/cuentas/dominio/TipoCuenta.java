package ec.udla.fintech.cuentas.dominio;

import java.util.Locale;

public enum TipoCuenta {
    AHORROS,
    CORRIENTE,
    TARJETA_CREDITO;

    /** Traduce el nombre que usa cada banco al tipo del modelo común; devuelve null si el banco no lo informa. */
    public static TipoCuenta desdeBanco(String valor) {
        if (valor == null || valor.isBlank()) {
            return null;
        }
        return switch (valor.trim().toUpperCase(Locale.ROOT)) {
            case "SAVINGS", "AHORROS", "AHORRO" -> AHORROS;
            case "CHECKING", "CORRIENTE" -> CORRIENTE;
            case "CREDIT_CARD", "TARJETA", "TARJETA_CREDITO" -> TARJETA_CREDITO;
            default -> null;
        };
    }
}
