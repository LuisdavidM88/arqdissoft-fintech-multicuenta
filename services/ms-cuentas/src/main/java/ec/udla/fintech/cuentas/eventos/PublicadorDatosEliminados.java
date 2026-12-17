package ec.udla.fintech.cuentas.eventos;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/** Publica DatosEliminados solo después de que el borrado quedó confirmado en PostgreSQL. */
@Component
public class PublicadorDatosEliminados {

    private static final Logger LOG = LoggerFactory.getLogger(PublicadorDatosEliminados.class);

    private final RabbitTemplate rabbit;

    public PublicadorDatosEliminados(RabbitTemplate rabbit) {
        this.rabbit = rabbit;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void publicar(EventoDatosEliminados evento) {
        try {
            rabbit.convertAndSend(ConfiguracionMensajeria.EXCHANGE_CONSENTIMIENTOS,
                    ConfiguracionMensajeria.CLAVE_DATOS_ELIMINADOS, evento, mensaje -> {
                        mensaje.getMessageProperties().setMessageId(evento.idEvento().toString());
                        mensaje.getMessageProperties().setType(EventoDatosEliminados.TIPO);
                        return mensaje;
                    });
        } catch (AmqpException e) {
            // El borrado ya ocurrió; solo falta su registro en la auditoría (misma limitación que MovimientoNuevo).
            LOG.error("No se pudo publicar DatosEliminados {}: {}", evento.idEvento(), e.getMessage());
        }
    }
}
