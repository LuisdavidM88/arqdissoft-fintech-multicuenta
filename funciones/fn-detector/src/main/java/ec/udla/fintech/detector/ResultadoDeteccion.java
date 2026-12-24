package ec.udla.fintech.detector;

import java.util.Optional;

/** Respuesta de los disparadores HTTP y Lambda: dice siempre si el movimiento es inusual, con el evento cuando lo es. */
public record ResultadoDeteccion(boolean inusual, MovimientoInusual evento) {

    static ResultadoDeteccion de(Optional<MovimientoInusual> evento) {
        return new ResultadoDeteccion(evento.isPresent(), evento.orElse(null));
    }
}
