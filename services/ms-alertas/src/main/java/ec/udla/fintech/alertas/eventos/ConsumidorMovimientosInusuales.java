package ec.udla.fintech.alertas.eventos;

import ec.udla.fintech.alertas.aplicacion.ServicioAlertas;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

/** Recibe los movimientos que la función detectora marcó como inusuales. */
@Component
public class ConsumidorMovimientosInusuales {

    private final ServicioAlertas alertas;

    public ConsumidorMovimientosInusuales(ServicioAlertas alertas) {
        this.alertas = alertas;
    }

    @RabbitListener(queues = ConfiguracionMensajeria.COLA_MOVIMIENTO_INUSUAL)
    public void recibir(MovimientoInusual movimiento) {
        if (movimiento == null || !movimiento.esValido()) {
            throw new AmqpRejectAndDontRequeueException("MovimientoInusual incompleto");
        }
        alertas.procesar(movimiento);
    }
}
