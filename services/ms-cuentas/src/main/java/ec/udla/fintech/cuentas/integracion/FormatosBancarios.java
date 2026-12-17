package ec.udla.fintech.cuentas.integracion;

import java.math.BigDecimal;

/** Utilidades para los formatos numéricos que usan los bancos. */
public final class FormatosBancarios {

    private FormatosBancarios() {
    }

    /** Convierte un número con formato latino ("2.164,38") a BigDecimal. */
    public static BigDecimal decimalLatino(String texto) {
        if (texto == null || texto.isBlank()) {
            throw new NumberFormatException("Valor vacío");
        }
        return new BigDecimal(texto.trim().replace(".", "").replace(',', '.'));
    }

    public static String enmascararParaLog(String numeroCuenta) {
        if (numeroCuenta == null || numeroCuenta.length() < 4) {
            return "****";
        }
        return "****" + numeroCuenta.substring(numeroCuenta.length() - 4);
    }
}
