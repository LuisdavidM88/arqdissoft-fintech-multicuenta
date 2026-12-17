package ec.udla.fintech.consentimiento.eventos;

import ec.udla.fintech.consentimiento.persistencia.EventoSaliente;
import ec.udla.fintech.consentimiento.persistencia.EventoSalienteRepositorio;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.Date;
import java.util.List;

/**
 * Relevo de la bandeja de salida: publica los eventos pendientes en orden y solo los marca como publicados
 * cuando RabbitMQ confirma que los recibió. Si el broker falla, se detiene y lo vuelve a intentar en la siguiente
 * vuelta. La entrega es "al menos una vez": los consumidores descartan duplicados por el identificador del evento.
 */
@Component
public class RelevoEventosSalientes {

    private static final Logger LOG = LoggerFactory.getLogger(RelevoEventosSalientes.class);

    private final EventoSalienteRepositorio eventos;
    private final RabbitTemplate rabbit;
    private final Clock reloj;
    private final int lote;
    private final long esperaConfirmacionMs;

    public RelevoEventosSalientes(EventoSalienteRepositorio eventos, RabbitTemplate rabbit, Clock reloj,
                                  @Value("${consentimiento.eventos.lote:50}") int lote,
                                  @Value("${consentimiento.eventos.espera-confirmacion-ms:5000}") long esperaConfirmacionMs) {
        this.eventos = eventos;
        this.rabbit = rabbit;
        this.reloj = reloj;
        this.lote = lote;
        this.esperaConfirmacionMs = esperaConfirmacionMs;
    }

    @Scheduled(fixedDelayString = "${consentimiento.eventos.relevo-ms:1000}",
            initialDelayString = "${consentimiento.eventos.relevo-ms:1000}")
    @Transactional
    public void publicarPendientes() {
        List<EventoSaliente> pendientes = eventos.bloquearPendientes(lote);
        int publicados = 0;
        for (EventoSaliente evento : pendientes) {
            try {
                publicar(evento);
                evento.marcarPublicado(reloj.instant());
                publicados++;
            } catch (RuntimeException e) {
                evento.registrarFallo(e.getMessage());
                LOG.warn("No se pudo publicar el evento {} ({}); queda pendiente: {}", evento.getId(), evento.getTipo(),
                        e.getMessage());
                break;   // se conserva el orden: los siguientes esperan a la próxima vuelta
            }
        }
        if (publicados > 0) {
            LOG.info("Eventos publicados desde la bandeja de salida: {} de {}", publicados, pendientes.size());
        }
    }

    private void publicar(EventoSaliente evento) {
        MessageProperties propiedades = new MessageProperties();
        propiedades.setContentType(MessageProperties.CONTENT_TYPE_JSON);
        propiedades.setContentEncoding(StandardCharsets.UTF_8.name());
        propiedades.setMessageId(evento.getId().toString());
        propiedades.setType(evento.getTipo());
        propiedades.setTimestamp(Date.from(evento.getCreadoEn()));
        propiedades.setDeliveryMode(MessageDeliveryMode.PERSISTENT);
        Message mensaje = new Message(evento.getCarga().getBytes(StandardCharsets.UTF_8), propiedades);
        rabbit.invoke(operaciones -> {
            operaciones.send(ConfiguracionMensajeria.EXCHANGE_CONSENTIMIENTOS, evento.getClaveEnrutamiento(), mensaje);
            operaciones.waitForConfirmsOrDie(esperaConfirmacionMs);
            return null;
        });
    }
}
