package ec.udla.fintech.recomendaciones.eventos;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** MovimientoNuevo que publica el servicio de cuentas en fm.movimientos. No trae el número de cuenta. */
public record EventoMovimientoNuevo(UUID idEvento, String tipoEvento, int version, Instant ocurridoEn, UUID titularId,
                                    UUID cuentaId, String bancoId, UUID movimientoId, String idExterno, Instant fecha,
                                    String tipo, BigDecimal monto, String moneda, String descripcion, String comercio) {

    public boolean esValido() {
        return idEvento != null && titularId != null && bancoId != null && movimientoId != null && fecha != null
                && ("DEBITO".equals(tipo) || "CREDITO".equals(tipo)) && monto != null && moneda != null;
    }
}
