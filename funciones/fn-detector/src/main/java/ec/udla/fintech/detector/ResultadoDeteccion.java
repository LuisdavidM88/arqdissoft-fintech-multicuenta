package ec.udla.fintech.detector;

/** Respuesta del disparador HTTP: dice siempre si el movimiento es inusual, con el evento cuando lo es. */
public record ResultadoDeteccion(boolean inusual, MovimientoInusual evento) {
}
