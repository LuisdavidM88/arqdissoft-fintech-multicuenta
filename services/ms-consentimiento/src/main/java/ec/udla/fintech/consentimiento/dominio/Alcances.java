package ec.udla.fintech.consentimiento.dominio;

import java.util.Collection;
import java.util.EnumSet;
import java.util.Set;
import java.util.stream.Collectors;

/** Convierte el alcance entre su forma en base de datos ("SALDOS,MOVIMIENTOS") y un conjunto ordenado. */
public final class Alcances {

    private Alcances() {
    }

    public static String aTexto(Collection<Alcance> alcance) {
        return EnumSet.copyOf(alcance).stream().map(Enum::name).collect(Collectors.joining(","));
    }

    public static Set<Alcance> desdeTexto(String texto) {
        EnumSet<Alcance> alcance = EnumSet.noneOf(Alcance.class);
        for (String parte : texto.split(",")) {
            if (!parte.isBlank()) {
                alcance.add(Alcance.valueOf(parte.trim()));
            }
        }
        return alcance;
    }
}
