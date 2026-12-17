package ec.udla.fintech.consentimiento.eventos;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import ec.udla.fintech.consentimiento.persistencia.EventoSaliente;
import ec.udla.fintech.consentimiento.persistencia.EventoSalienteRepositorio;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Guarda el evento en la bandeja de salida dentro de la transacción de quien lo emite: o se confirman juntos el
 * cambio y el evento, o ninguno de los dos.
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
    public void guardar(EventoConsentimiento evento) {
        try {
            eventos.save(EventoSaliente.pendiente(evento.idEvento(), evento.tipoEvento(), evento.claveEnrutamiento(),
                    json.writeValueAsString(evento), evento.ocurridoEn()));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("No se pudo convertir el evento a JSON", e);
        }
    }
}
