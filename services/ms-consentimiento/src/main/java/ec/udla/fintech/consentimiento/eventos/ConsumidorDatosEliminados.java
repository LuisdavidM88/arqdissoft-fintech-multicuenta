package ec.udla.fintech.consentimiento.eventos;

import ec.udla.fintech.consentimiento.aplicacion.ServicioAuditoria;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

/** Deja en la auditoría del titular que el servicio de cuentas eliminó sus datos (cierre del ciclo de revocación). */
@Component
public class ConsumidorDatosEliminados {

    private static final Logger LOG = LoggerFactory.getLogger(ConsumidorDatosEliminados.class);

    private final ServicioAuditoria auditoria;

    public ConsumidorDatosEliminados(ServicioAuditoria auditoria) {
        this.auditoria = auditoria;
    }

    @RabbitListener(queues = ConfiguracionMensajeria.COLA_DATOS_ELIMINADOS)
    public void recibir(EventoDatosEliminados evento) {
        if (evento == null || evento.idEvento() == null || evento.titularId() == null || evento.bancoId() == null) {
            throw new AmqpRejectAndDontRequeueException("Evento DatosEliminados incompleto");
        }
        boolean nuevo = auditoria.registrarEliminacionDeCuentas(evento);
        LOG.info("DatosEliminados {} del {}: {}", evento.idEvento(), evento.bancoId(), nuevo ? "auditado" : "duplicado");
    }
}
