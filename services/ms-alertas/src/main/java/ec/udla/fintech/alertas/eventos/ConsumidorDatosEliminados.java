package ec.udla.fintech.alertas.eventos;

import ec.udla.fintech.alertas.aplicacion.ServicioAlertas;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

/**
 * Cuando el servicio de cuentas borra los movimientos de un banco (consentimiento revocado o vencido), se borran
 * también las alertas que salieron de ellos. Es idempotente: borrar dos veces no cambia nada.
 */
@Component
public class ConsumidorDatosEliminados {

    private static final Logger LOG = LoggerFactory.getLogger(ConsumidorDatosEliminados.class);

    private final ServicioAlertas alertas;

    public ConsumidorDatosEliminados(ServicioAlertas alertas) {
        this.alertas = alertas;
    }

    @RabbitListener(queues = ConfiguracionMensajeria.COLA_DATOS_ELIMINADOS)
    public void recibir(EventoDatosEliminados evento) {
        if (evento == null || evento.titularId() == null || evento.bancoId() == null) {
            throw new AmqpRejectAndDontRequeueException("Evento DatosEliminados incompleto");
        }
        int borradas = alertas.eliminarDeBanco(evento.titularId(), evento.bancoId());
        LOG.info("DatosEliminados {} del {}: {} alertas eliminadas", evento.idEvento(), evento.bancoId(), borradas);
    }
}
