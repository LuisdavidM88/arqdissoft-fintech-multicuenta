package ec.udla.fintech.alertas.eventos;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Set;
import java.util.UUID;

/** Evento del servicio de consentimiento (otorgado, revocado o vencido). */
public record EventoConsentimiento(UUID idEvento, String tipoEvento, int version, Instant ocurridoEn,
                                   UUID consentimientoId, UUID titularId, String bancoId, String finalidad,
                                   Set<String> alcance, String estado, LocalDate vigenteHasta, String motivo) {

    public static final String OTORGADO = "ConsentimientoOtorgado";
    public static final String VENCIDO = "ConsentimientoVencido";
    /** La única finalidad que autoriza a este servicio a usar los movimientos. */
    public static final String FINALIDAD = "DETECTAR_MOVIMIENTOS_INUSUALES";

    public boolean esOtorgado() {
        return OTORGADO.equals(tipoEvento);
    }

    public String estadoFinal() {
        return VENCIDO.equals(tipoEvento) ? "VENCIDO" : "REVOCADO";
    }

    public boolean esValido() {
        return idEvento != null && consentimientoId != null && titularId != null && bancoId != null
                && finalidad != null && alcance != null && !alcance.isEmpty() && vigenteHasta != null;
    }
}
