package ec.udla.fintech.notificador;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Evento que publica el servicio de alertas en fm.alertas (clave alerta.creada). */
public record AlertaCreada(UUID idEvento, String tipoEvento, int version, Instant ocurridoEn, UUID alertaId,
                           UUID titularId, String bancoId, String motivo, BigDecimal monto, String moneda,
                           String comercio, Instant fechaMovimiento, List<String> canales,
                           List<DispositivoDestino> dispositivos) {

    public record DispositivoDestino(String plataforma, String tokenPush) {
    }

    public boolean esValida() {
        return alertaId != null && titularId != null && motivo != null && monto != null && moneda != null
                && canales != null && !canales.isEmpty();
    }

    public boolean pideCanal(String canal) {
        return canales.contains(canal);
    }
}
