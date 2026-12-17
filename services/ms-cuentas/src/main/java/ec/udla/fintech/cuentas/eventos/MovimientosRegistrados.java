package ec.udla.fintech.cuentas.eventos;

import java.util.List;

/** Evento interno de la aplicación: se emite dentro de la transacción y se publica al confirmarse. */
public record MovimientosRegistrados(List<EventoMovimientoNuevo> eventos) {
}
