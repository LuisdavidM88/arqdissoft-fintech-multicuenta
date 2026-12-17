package ec.udla.fintech.cuentas.dominio;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

/** Importe con su moneda. Siempre se guarda con dos decimales. */
public record Dinero(BigDecimal monto, String moneda) {

    public Dinero {
        Objects.requireNonNull(monto, "monto");
        Objects.requireNonNull(moneda, "moneda");
        monto = monto.setScale(2, RoundingMode.HALF_UP);
        moneda = moneda.trim().toUpperCase(java.util.Locale.ROOT);
    }

    public static Dinero usd(String monto) {
        return new Dinero(new BigDecimal(monto), "USD");
    }
}
