package ec.udla.fintech.consentimiento.dominio;

import java.util.Set;

/** Ciclo de vida de una solicitud: RECIBIDA → EN_REVISION → ATENDIDA | RECHAZADA. */
public enum EstadoSolicitud {
    RECIBIDA, EN_REVISION, ATENDIDA, RECHAZADA;

    public boolean esFinal() {
        return this == ATENDIDA || this == RECHAZADA;
    }

    public boolean puedePasarA(EstadoSolicitud siguiente) {
        return switch (this) {
            case RECIBIDA -> Set.of(EN_REVISION, ATENDIDA, RECHAZADA).contains(siguiente);
            case EN_REVISION -> Set.of(ATENDIDA, RECHAZADA).contains(siguiente);
            case ATENDIDA, RECHAZADA -> false;
        };
    }
}
