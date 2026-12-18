package ec.udla.fintech.recomendaciones.aplicacion;

import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;

import org.springframework.stereotype.Component;

/** Arma la ventana de análisis y reúne lo que proponen todas las estrategias, de mayor a menor ahorro. */
@Component
public class MotorRecomendaciones {

    private final List<EstrategiaRecomendacion> estrategias;
    private final PropiedadesRecomendaciones propiedades;

    public MotorRecomendaciones(List<EstrategiaRecomendacion> estrategias, PropiedadesRecomendaciones propiedades) {
        this.estrategias = estrategias;
        this.propiedades = propiedades;
    }

    /**
     * La ventana termina en el movimiento más reciente y no en la fecha de hoy: si el titular no sincroniza por unos
     * días, sus recomendaciones no se vacían.
     */
    public Periodo periodo(List<MovimientoAnalizado> movimientos) {
        if (movimientos.isEmpty()) {
            return new Periodo(null, null, List.of());
        }
        Instant hasta = movimientos.stream().map(MovimientoAnalizado::fecha).max(Comparator.naturalOrder()).orElseThrow();
        Instant desde = hasta.minus(Duration.ofDays(propiedades.ventanaDias()));
        List<MovimientoAnalizado> enVentana = movimientos.stream()
                .filter(m -> m.fecha().isAfter(desde))
                .sorted(Comparator.comparing(MovimientoAnalizado::fecha)).toList();
        return new Periodo(desde, hasta, enVentana);
    }

    public List<Propuesta> evaluar(List<MovimientoAnalizado> movimientos) {
        Periodo periodo = periodo(movimientos);
        if (periodo.vacio()) {
            return List.of();
        }
        return estrategias.stream().flatMap(e -> e.evaluar(periodo).stream())
                .sorted(Comparator.comparing(Propuesta::ahorroMensual).reversed()).toList();
    }
}
