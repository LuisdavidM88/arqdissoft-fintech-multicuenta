package ec.udla.fintech.detector;

import org.springframework.amqp.support.AmqpHeaders;
import org.springframework.messaging.Message;
import org.springframework.messaging.support.MessageBuilder;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Evento de salida. Su idEvento se deriva del MovimientoNuevo: si el mismo movimiento se procesa dos veces, sale el
 * mismo idEvento y el servicio de alertas lo descarta (Idempotent Consumer).
 */
public record MovimientoInusual(UUID idEvento, String tipoEvento, int version, Instant ocurridoEn, UUID idEventoOrigen,
                                UUID titularId, UUID cuentaId, String bancoId, UUID movimientoId, Instant fecha,
                                BigDecimal monto, String moneda, String descripcion, String comercio,
                                List<Senal> senales, Integer cantidadDebitos30Dias, BigDecimal promedioDebito30Dias,
                                BigDecimal vecesPromedio) {

    public static final String TIPO = "MovimientoInusual";

    public static MovimientoInusual de(MovimientoNuevo m, List<Senal> senales, BigDecimal vecesPromedio, Instant ahora) {
        UUID id = UUID.nameUUIDFromBytes(("movimiento-inusual:" + m.idEvento()).getBytes(StandardCharsets.UTF_8));
        MovimientoNuevo.ContextoGasto c = m.contexto();
        return new MovimientoInusual(id, TIPO, 1, ahora, m.idEvento(), m.titularId(), m.cuentaId(), m.bancoId(),
                m.movimientoId(), m.fecha(), m.monto(), m.moneda(), m.descripcion(), m.comercio(), senales,
                c == null ? null : c.cantidadDebitos30Dias(), c == null ? null : c.promedioDebito30Dias(), vecesPromedio);
    }

    public Message<MovimientoInusual> comoMensaje() {
        return MessageBuilder.withPayload(this)
                .setHeader(AmqpHeaders.MESSAGE_ID, idEvento.toString())
                .setHeader(AmqpHeaders.TYPE, TIPO)
                .build();
    }
}
