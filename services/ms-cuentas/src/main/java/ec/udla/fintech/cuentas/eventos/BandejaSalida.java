package ec.udla.fintech.cuentas.eventos;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import ec.udla.fintech.cuentas.persistencia.EventoSaliente;
import ec.udla.fintech.cuentas.persistencia.EventoSalienteRepositorio;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

/**
 * Guarda los eventos en la misma transacción que los datos (Transactional Outbox): si RabbitMQ está caído no se
 * pierden, y si la transacción se revierte no sale ningún evento de algo que no quedó guardado.
 */
@Component
public class BandejaSalida {

    private final EventoSalienteRepositorio eventos;
    private final ObjectMapper json;

    public BandejaSalida(EventoSalienteRepositorio eventos, ObjectMapper json) {
        this.eventos = eventos;
        this.json = json;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void guardar(EventoMovimientoNuevo evento) {
        guardar(evento.idEvento(), EventoMovimientoNuevo.TIPO, ConfiguracionMensajeria.EXCHANGE_MOVIMIENTOS,
                ConfiguracionMensajeria.CLAVE_MOVIMIENTO_NUEVO, evento, evento.ocurridoEn());
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void guardar(EventoDatosEliminados evento) {
        guardar(evento.idEvento(), EventoDatosEliminados.TIPO, ConfiguracionMensajeria.EXCHANGE_CONSENTIMIENTOS,
                ConfiguracionMensajeria.CLAVE_DATOS_ELIMINADOS, evento, evento.ocurridoEn());
    }

    private void guardar(UUID id, String tipo, String exchange, String clave, Object evento, Instant ocurridoEn) {
        try {
            eventos.save(EventoSaliente.pendiente(id, tipo, exchange, clave, json.writeValueAsString(evento), ocurridoEn));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("No se pudo convertir el evento a JSON", e);
        }
    }
}
