package ec.udla.fintech.detector;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Evento que publica el servicio de cuentas en fm.movimientos (clave movimiento.nuevo). */
public record MovimientoNuevo(UUID idEvento, String tipoEvento, int version, Instant ocurridoEn, UUID titularId,
                              UUID cuentaId, String bancoId, UUID movimientoId, String idExterno, Instant fecha,
                              String tipo, BigDecimal monto, String moneda, String descripcion, String comercio,
                              ContextoGasto contexto) {

    /** Gasto de la misma cuenta en los 30 días anteriores; promedio null si no hubo débitos. */
    public record ContextoGasto(int cantidadDebitos30Dias, BigDecimal promedioDebito30Dias) {
    }

    public boolean esDebito() {
        return "DEBITO".equals(tipo);
    }

    public boolean esValido() {
        return idEvento != null && titularId != null && cuentaId != null && bancoId != null && movimientoId != null
                && fecha != null && tipo != null && monto != null && moneda != null;
    }
}
