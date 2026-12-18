package ec.udla.fintech.alertas.eventos;

import ec.udla.fintech.alertas.dominio.Senal;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Evento que publica la función detectora en fm.alertas con la clave movimiento.inusual. */
public record MovimientoInusual(UUID idEvento, String tipoEvento, int version, Instant ocurridoEn, UUID idEventoOrigen,
                                UUID titularId, UUID cuentaId, String bancoId, UUID movimientoId, Instant fecha,
                                BigDecimal monto, String moneda, String descripcion, String comercio,
                                List<Senal> senales, Integer cantidadDebitos30Dias, BigDecimal promedioDebito30Dias,
                                BigDecimal vecesPromedio) {

    public boolean esValido() {
        return idEvento != null && titularId != null && cuentaId != null && bancoId != null && movimientoId != null
                && fecha != null && monto != null && moneda != null && senales != null && !senales.isEmpty();
    }
}
