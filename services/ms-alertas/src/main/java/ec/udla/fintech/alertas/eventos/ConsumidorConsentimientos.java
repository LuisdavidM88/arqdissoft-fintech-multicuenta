package ec.udla.fintech.alertas.eventos;

import ec.udla.fintech.alertas.aplicacion.ServicioConsentimientos;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

/** Recibe ConsentimientoOtorgado, ConsentimientoRevocado y ConsentimientoVencido de fm.consentimientos. */
@Component
public class ConsumidorConsentimientos {

    private final ServicioConsentimientos consentimientos;

    public ConsumidorConsentimientos(ServicioConsentimientos consentimientos) {
        this.consentimientos = consentimientos;
    }

    @RabbitListener(queues = {ConfiguracionMensajeria.COLA_CONSENTIMIENTO_OTORGADO,
            ConfiguracionMensajeria.COLA_CONSENTIMIENTO_REVOCADO})
    public void recibir(EventoConsentimiento evento) {
        if (evento == null || !evento.esValido()) {
            throw new AmqpRejectAndDontRequeueException("Evento de consentimiento incompleto");
        }
        consentimientos.registrar(evento);
    }
}
