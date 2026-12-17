package ec.udla.fintech.cuentas.eventos;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Publica los eventos MovimientoNuevo solo después de que la transacción se confirmó en PostgreSQL:
 * nunca sale un evento de un movimiento que no quedó guardado.
 */
@Component
public class PublicadorEventosMovimiento {

    private static final Logger LOG = LoggerFactory.getLogger(PublicadorEventosMovimiento.class);

    private final RabbitTemplate rabbit;

    public PublicadorEventosMovimiento(RabbitTemplate rabbit) {
        this.rabbit = rabbit;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void publicar(MovimientosRegistrados lote) {
        int publicados = 0;
        for (EventoMovimientoNuevo evento : lote.eventos()) {
            try {
                rabbit.convertAndSend(ConfiguracionMensajeria.EXCHANGE_MOVIMIENTOS,
                        ConfiguracionMensajeria.CLAVE_MOVIMIENTO_NUEVO, evento, mensaje -> {
                            mensaje.getMessageProperties().setMessageId(evento.idEvento().toString());
                            mensaje.getMessageProperties().setType(EventoMovimientoNuevo.TIPO);
                            return mensaje;
                        });
                publicados++;
            } catch (AmqpException e) {
                // Limitación conocida: sin una tabla outbox, si RabbitMQ no está disponible el evento se pierde.
                LOG.error("No se pudo publicar el evento {} del movimiento {}: {}",
                        evento.idEvento(), evento.movimientoId(), e.getMessage());
            }
        }
        LOG.info("Eventos MovimientoNuevo publicados: {} de {}", publicados, lote.eventos().size());
    }
}
