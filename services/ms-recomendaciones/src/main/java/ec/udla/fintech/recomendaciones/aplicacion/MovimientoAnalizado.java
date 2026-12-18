package ec.udla.fintech.recomendaciones.aplicacion;

import java.math.BigDecimal;
import java.time.Instant;

import ec.udla.fintech.recomendaciones.dominio.Categoria;

/** Movimiento tal como lo usa el motor: monto siempre positivo y el tipo indica el sentido. */
public record MovimientoAnalizado(String bancoId, Instant fecha, boolean debito, BigDecimal monto, String comercio,
                                  Categoria categoria, String servicio) {
}
