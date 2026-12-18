package ec.udla.fintech.recomendaciones.aplicacion;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.function.Predicate;

/** Movimientos de la ventana de análisis (los últimos N días hasta el movimiento más reciente del titular). */
public record Periodo(Instant desde, Instant hasta, List<MovimientoAnalizado> movimientos) {

    public boolean vacio() {
        return movimientos.isEmpty();
    }

    public List<MovimientoAnalizado> debitos() {
        return movimientos.stream().filter(MovimientoAnalizado::debito).toList();
    }

    public BigDecimal ingresos() {
        return suma(m -> !m.debito());
    }

    public static BigDecimal total(List<MovimientoAnalizado> lista) {
        return lista.stream().map(MovimientoAnalizado::monto).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private BigDecimal suma(Predicate<MovimientoAnalizado> filtro) {
        return total(movimientos.stream().filter(filtro).toList());
    }
}
