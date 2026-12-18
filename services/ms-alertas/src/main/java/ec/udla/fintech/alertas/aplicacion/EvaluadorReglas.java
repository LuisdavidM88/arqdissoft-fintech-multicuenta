package ec.udla.fintech.alertas.aplicacion;

import ec.udla.fintech.alertas.dominio.Canales;
import ec.udla.fintech.alertas.dominio.Senal;
import ec.udla.fintech.alertas.eventos.MovimientoInusual;
import ec.udla.fintech.alertas.persistencia.Regla;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Decide si un movimiento marcado por la función detectora termina en alerta.
 * <ul>
 *   <li>MONTO_ATIPICO siempre genera alerta: es la protección básica contra fraudes.</li>
 *   <li>Las reglas activas del usuario agregan motivos y deciden los canales.</li>
 *   <li>Si el usuario no tiene reglas, las otras señales (horario nocturno, monto elevado) también generan alerta.</li>
 * </ul>
 * Sin motivos, el movimiento se descarta. Es una clase sin estado: se prueba sin base de datos.
 */
@Component
public class EvaluadorReglas {

    private static final ZoneId ZONA = ZoneId.of("America/Guayaquil");
    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm");
    private static final Locale ECUADOR = Locale.forLanguageTag("es-EC");

    public Optional<Decision> evaluar(MovimientoInusual movimiento, List<Regla> reglasActivas, boolean comercioReconocido) {
        List<String> motivos = new ArrayList<>();
        Set<String> canales = new LinkedHashSet<>();
        UUID reglaId = null;
        LocalTime hora = movimiento.fecha().atZone(ZONA).toLocalTime();

        if (movimiento.senales().contains(Senal.MONTO_ATIPICO)) {
            motivos.add(textoMontoAtipico(movimiento));
        }
        for (Regla regla : reglasActivas) {
            Optional<String> motivo = switch (regla.getTipo()) {
                case MONTO_MAXIMO -> movimiento.monto().compareTo(regla.getMontoMaximo()) > 0
                        ? Optional.of("El monto supera tu límite de " + dinero(regla.getMontoMaximo(), movimiento.moneda()))
                        : Optional.empty();
                case HORARIO -> enFranja(hora, regla.getHoraDesde(), regla.getHoraHasta())
                        ? Optional.of("Movimiento a las " + HORA.format(hora) + ", dentro de tu horario de alerta ("
                        + HORA.format(regla.getHoraDesde()) + "–" + HORA.format(regla.getHoraHasta()) + ")")
                        : Optional.empty();
                case COMERCIO_NUEVO -> movimiento.comercio() != null && !comercioReconocido
                        ? Optional.of("Comercio que no has reconocido: " + movimiento.comercio())
                        : Optional.empty();
            };
            if (motivo.isPresent()) {
                motivos.add(motivo.get());
                canales.addAll(regla.getCanales());
                if (reglaId == null) {
                    reglaId = regla.getId();
                }
            }
        }
        if (reglasActivas.isEmpty()) {
            if (movimiento.senales().contains(Senal.HORARIO_NOCTURNO)) {
                motivos.add("Movimiento en horario nocturno (" + HORA.format(hora) + ")");
            }
            if (movimiento.senales().contains(Senal.MONTO_ELEVADO)) {
                motivos.add("Monto elevado: " + dinero(movimiento.monto(), movimiento.moneda()));
            }
        }
        if (motivos.isEmpty()) {
            return Optional.empty();
        }
        if (canales.isEmpty()) {
            canales.addAll(Canales.TODOS);
        }
        return Optional.of(new Decision(motivos, reglaId, canales));
    }

    /** La franja puede cruzar la medianoche, por ejemplo de 23:00 a 06:00. */
    static boolean enFranja(LocalTime hora, LocalTime desde, LocalTime hasta) {
        if (desde.isBefore(hasta)) {
            return !hora.isBefore(desde) && hora.isBefore(hasta);
        }
        return !hora.isBefore(desde) || hora.isBefore(hasta);
    }

    private static String textoMontoAtipico(MovimientoInusual m) {
        if (m.vecesPromedio() != null) {
            int veces = m.vecesPromedio().setScale(0, RoundingMode.DOWN).intValue();
            return "El monto supera " + veces + " veces tu promedio de 30 días ("
                    + dinero(m.promedioDebito30Dias(), m.moneda()) + ")";
        }
        return "El monto está muy por encima de tu gasto habitual";
    }

    static String dinero(BigDecimal monto, String moneda) {
        return String.format(ECUADOR, "%,.2f %s", monto, moneda);
    }
}
