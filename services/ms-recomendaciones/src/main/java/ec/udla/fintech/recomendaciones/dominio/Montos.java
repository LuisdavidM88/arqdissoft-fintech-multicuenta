package ec.udla.fintech.recomendaciones.dominio;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

/** Formato de montos y porcentajes como se leen en Ecuador: 1.850,00 USD y 47 %. */
public final class Montos {

    private static final Locale ES_EC = Locale.of("es", "EC");

    private Montos() {
    }

    public static String usd(BigDecimal monto) {
        DecimalFormatSymbols simbolos = DecimalFormatSymbols.getInstance(ES_EC);
        simbolos.setDecimalSeparator(',');
        simbolos.setGroupingSeparator('.');
        DecimalFormat formato = new DecimalFormat("#,##0.00", simbolos);
        return formato.format(monto.setScale(2, RoundingMode.HALF_UP)) + " USD";
    }

    public static String porcentaje(BigDecimal fraccion) {
        return fraccion.multiply(BigDecimal.valueOf(100)).setScale(0, RoundingMode.HALF_UP).toPlainString() + " %";
    }

    public static String banco(String bancoId) {
        return bancoId == null ? "banco" : "Banco " + bancoId.substring(bancoId.length() - 1);
    }

    /** Une nombres en español: "A", "A y B", "A, B y C". */
    public static String lista(java.util.List<String> nombres) {
        if (nombres.size() <= 1) {
            return String.join("", nombres);
        }
        return String.join(", ", nombres.subList(0, nombres.size() - 1)) + " y " + nombres.getLast();
    }
}
