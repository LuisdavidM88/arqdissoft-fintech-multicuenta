package ec.udla.fintech.consentimiento.aplicacion;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

/** Las fechas de vigencia y los filtros por día se interpretan en la hora de Ecuador continental. */
public final class Fechas {

    public static final ZoneId ZONA = ZoneId.of("America/Guayaquil");

    private Fechas() {
    }

    public static LocalDate hoy(Clock reloj) {
        return LocalDate.now(reloj.withZone(ZONA));
    }

    public static Instant inicioDelDia(LocalDate dia) {
        return dia.atStartOfDay(ZONA).toInstant();
    }
}
