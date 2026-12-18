package ec.udla.fintech.alertas.eventos;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import ec.udla.fintech.alertas.persistencia.EventoSaliente;
import ec.udla.fintech.alertas.persistencia.EventoSalienteRepositorio;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Guarda AlertaCreada en la misma transacción que la alerta (Transactional Outbox). */
@Component
public class BandejaSalida {

    private final EventoSalienteRepositorio eventos;
    private final ObjectMapper json;

    public BandejaSalida(EventoSalienteRepositorio eventos, ObjectMapper json) {
        this.eventos = eventos;
        this.json = json;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void guardar(AlertaCreada evento) {
        try {
            eventos.save(EventoSaliente.pendiente(evento.idEvento(), AlertaCreada.TIPO, AlertaCreada.CLAVE,
                    json.writeValueAsString(evento), evento.ocurridoEn()));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("No se pudo convertir el evento a JSON", e);
        }
    }
}
