package ec.udla.fintech.alertas.eventos;

import ec.udla.fintech.alertas.persistencia.Alerta;
import ec.udla.fintech.alertas.persistencia.Dispositivo;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Evento para la función notificadora. Lleva los tokens push del usuario (los administra este servicio) pero no su
 * correo: la función lo pide al servicio de consentimiento solo si el canal correo está activo.
 */
public record AlertaCreada(UUID idEvento, String tipoEvento, int version, Instant ocurridoEn, UUID alertaId,
                           UUID titularId, String bancoId, String motivo, BigDecimal monto, String moneda,
                           String comercio, Instant fechaMovimiento, List<String> canales,
                           List<DispositivoDestino> dispositivos) {

    public static final String TIPO = "AlertaCreada";
    public static final String CLAVE = "alerta.creada";

    public record DispositivoDestino(String plataforma, String tokenPush) {
    }

    public static AlertaCreada de(Alerta a, List<Dispositivo> dispositivos, Instant ahora) {
        UUID id = UUID.nameUUIDFromBytes(("alerta-creada:" + a.getId()).getBytes(StandardCharsets.UTF_8));
        return new AlertaCreada(id, TIPO, 1, ahora, a.getId(), a.getTitularId(), a.getBancoId(), a.getMotivo(),
                a.getMonto(), a.getMoneda(), a.getComercio(), a.getFechaMovimiento(), a.getCanales(),
                dispositivos.stream().map(d -> new DispositivoDestino(d.getPlataforma(), d.getTokenPush())).toList());
    }
}
