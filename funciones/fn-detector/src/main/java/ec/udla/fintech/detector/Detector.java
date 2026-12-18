package ec.udla.fintech.detector;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Reglas de detección. No consulta bases de datos ni otros servicios: compara el débito con el contexto de gasto
 * que trae el propio evento, por eso puede escalar a muchas instancias o a cero sin coordinarse.
 */
@Component
public class Detector {

    private static final Logger LOG = LoggerFactory.getLogger(Detector.class);
    private static final ZoneId ZONA = ZoneId.of("America/Guayaquil");

    private final PropiedadesDetector propiedades;
    private final Clock reloj;

    public Detector(PropiedadesDetector propiedades, Clock reloj) {
        this.propiedades = propiedades;
        this.reloj = reloj;
    }

    public Optional<MovimientoInusual> evaluar(MovimientoNuevo movimiento) {
        if (movimiento == null || !movimiento.esValido()) {
            throw new IllegalArgumentException("MovimientoNuevo incompleto");
        }
        if (!movimiento.esDebito()) {
            return Optional.empty();
        }
        List<Senal> senales = new ArrayList<>();
        BigDecimal veces = vecesPromedio(movimiento);
        if (veces != null && veces.compareTo(propiedades.factorAtipico()) > 0) {
            senales.add(Senal.MONTO_ATIPICO);
        }
        LocalTime hora = movimiento.fecha().atZone(ZONA).toLocalTime();
        if (tieneHora(hora) && !hora.isBefore(propiedades.horaNocturnaDesde())
                && hora.isBefore(propiedades.horaNocturnaHasta())) {
            senales.add(Senal.HORARIO_NOCTURNO);
        }
        if (movimiento.monto().compareTo(propiedades.montoElevado()) >= 0) {
            senales.add(Senal.MONTO_ELEVADO);
        }
        if (senales.isEmpty()) {
            return Optional.empty();
        }
        LOG.info("Movimiento {} inusual: {}", movimiento.movimientoId(), senales);
        return Optional.of(MovimientoInusual.de(movimiento, senales, veces, reloj.instant()));
    }

    /**
     * Algunos bancos (el C, con su extracto CSV) informan solo la fecha: el movimiento llega a las 00:00:00 y esa hora
     * no es real, así que no cuenta como horario nocturno.
     */
    private static boolean tieneHora(LocalTime hora) {
        return !hora.equals(LocalTime.MIDNIGHT);
    }

    /** Cuántas veces el débito supera el promedio; null si no hay historial suficiente para comparar. */
    private BigDecimal vecesPromedio(MovimientoNuevo m) {
        MovimientoNuevo.ContextoGasto c = m.contexto();
        if (c == null || c.promedioDebito30Dias() == null || c.cantidadDebitos30Dias() < propiedades.minimoDebitos()
                || c.promedioDebito30Dias().signum() <= 0) {
            return null;
        }
        return m.monto().divide(c.promedioDebito30Dias(), 2, RoundingMode.HALF_UP);
    }
}
