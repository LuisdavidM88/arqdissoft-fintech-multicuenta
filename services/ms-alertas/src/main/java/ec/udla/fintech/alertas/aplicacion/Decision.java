package ec.udla.fintech.alertas.aplicacion;

import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Resultado de evaluar un movimiento inusual.
 *
 * @param reglaId primera regla del usuario que se cumplió; null si la alerta sale solo de las señales del detector
 */
public record Decision(List<String> motivos, UUID reglaId, Set<String> canales) {

    public String motivo() {
        return String.join("; ", motivos);
    }
}
