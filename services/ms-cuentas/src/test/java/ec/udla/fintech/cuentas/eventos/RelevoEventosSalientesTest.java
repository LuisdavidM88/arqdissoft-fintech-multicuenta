package ec.udla.fintech.cuentas.eventos;

import ec.udla.fintech.cuentas.persistencia.EventoSaliente;
import ec.udla.fintech.cuentas.persistencia.EventoSalienteRepositorio;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.AmqpConnectException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Qué pasa con la bandeja de salida cuando RabbitMQ se cae y cuando vuelve. */
class RelevoEventosSalientesTest {

    private final EventoSalienteRepositorio eventos = mock(EventoSalienteRepositorio.class);
    private final RabbitTemplate rabbit = mock(RabbitTemplate.class);
    private final RelevoEventosSalientes relevo = new RelevoEventosSalientes(eventos, rabbit, 50, 1000);

    private static EventoSaliente pendiente() {
        return EventoSaliente.pendiente(UUID.randomUUID(), EventoMovimientoNuevo.TIPO,
                ConfiguracionMensajeria.EXCHANGE_MOVIMIENTOS, ConfiguracionMensajeria.CLAVE_MOVIMIENTO_NUEVO, "{}",
                Instant.now());
    }

    @Test
    void conRabbitCaidoNoSePierdeNingunEventoYSePublicanEnOrdenAlVolver() {
        EventoSaliente primero = pendiente();
        EventoSaliente segundo = pendiente();
        when(eventos.bloquearPendientes(anyInt())).thenReturn(List.of(primero, segundo));
        when(rabbit.invoke(any())).thenThrow(new AmqpConnectException(new java.net.ConnectException("caído")));

        relevo.publicarPendientes();

        verify(eventos, never()).delete(any());
        verify(rabbit, times(1)).invoke(any());   // se detiene en el primero para conservar el orden
        assertThat(primero.getIntentos()).isEqualTo(1);
        assertThat(primero.getUltimoError()).contains("caído");
        assertThat(segundo.getIntentos()).isZero();

        reset(rabbit);
        relevo.publicarPendientes();

        var orden = inOrder(eventos);
        orden.verify(eventos).delete(primero);
        orden.verify(eventos).delete(segundo);
    }
}
