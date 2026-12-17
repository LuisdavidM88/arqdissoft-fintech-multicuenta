package ec.udla.fintech.cuentas.eventos;

import ec.udla.fintech.cuentas.aplicacion.ServicioAutorizaciones;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

/**
 * Recibe los consentimientos otorgados, revocados y vencidos. Si el procesamiento falla se reintenta tres veces
 * y después el mensaje queda en la cola .dlq para revisarlo; un evento incompleto va directo a la .dlq.
 */
@Component
public class ConsumidorEventosConsentimiento {

    private static final Logger LOG = LoggerFactory.getLogger(ConsumidorEventosConsentimiento.class);

    private final ServicioAutorizaciones autorizaciones;

    public ConsumidorEventosConsentimiento(ServicioAutorizaciones autorizaciones) {
        this.autorizaciones = autorizaciones;
    }

    @RabbitListener(queues = {ConfiguracionMensajeria.COLA_CONSENTIMIENTO_OTORGADO,
            ConfiguracionMensajeria.COLA_CONSENTIMIENTO_REVOCADO})
    public void recibir(EventoConsentimiento evento) {
        if (evento == null || !evento.esValido()) {
            throw new AmqpRejectAndDontRequeueException("Evento de consentimiento incompleto o desconocido");
        }
        LOG.info("{} {} del {}", evento.tipoEvento(), evento.consentimientoId(), evento.bancoId());
        autorizaciones.registrar(evento);
    }
}
