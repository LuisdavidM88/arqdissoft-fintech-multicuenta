package ec.udla.fintech.recomendaciones.eventos;

import ec.udla.fintech.recomendaciones.aplicacion.ServicioDatos;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

/**
 * Consumidores de las cuatro colas. Un mensaje inválido va directo a su .dlq; un error transitorio (base caída) se
 * reintenta tres veces y después también termina en la .dlq, sin bloquear la cola.
 */
@Component
public class Consumidores {

    private static final Logger LOG = LoggerFactory.getLogger(Consumidores.class);

    private final ServicioDatos datos;

    public Consumidores(ServicioDatos datos) {
        this.datos = datos;
    }

    @RabbitListener(queues = ConfiguracionMensajeria.COLA_MOVIMIENTO_NUEVO)
    public void movimientoNuevo(EventoMovimientoNuevo evento) {
        if (evento == null || !evento.esValido()) {
            throw new AmqpRejectAndDontRequeueException("Evento MovimientoNuevo incompleto");
        }
        if (!datos.registrarMovimiento(evento)) {
            LOG.debug("MovimientoNuevo {} ya registrado o descartado", evento.idEvento());
        }
    }

    @RabbitListener(queues = {ConfiguracionMensajeria.COLA_CONSENTIMIENTO_OTORGADO,
            ConfiguracionMensajeria.COLA_CONSENTIMIENTO_REVOCADO})
    public void consentimiento(EventoConsentimiento evento) {
        if (evento == null || !evento.esValido()) {
            throw new AmqpRejectAndDontRequeueException("Evento de consentimiento incompleto");
        }
        datos.registrarConsentimiento(evento);
    }

    @RabbitListener(queues = ConfiguracionMensajeria.COLA_DATOS_ELIMINADOS)
    public void datosEliminados(EventoDatosEliminados evento) {
        if (evento == null || evento.titularId() == null || evento.bancoId() == null) {
            throw new AmqpRejectAndDontRequeueException("Evento DatosEliminados incompleto");
        }
        int borrados = datos.eliminarDatosDeBanco(evento.titularId(), evento.bancoId());
        LOG.info("DatosEliminados {} del {}: {} movimientos eliminados", evento.idEvento(), evento.bancoId(), borrados);
    }
}
