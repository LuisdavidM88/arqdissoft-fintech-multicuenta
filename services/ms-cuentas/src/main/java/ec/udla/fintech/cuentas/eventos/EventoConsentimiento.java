package ec.udla.fintech.cuentas.eventos;

import ec.udla.fintech.cuentas.dominio.BancoId;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Set;
import java.util.UUID;

/** Evento que publica el servicio de consentimiento en fm.consentimientos (otorgado, revocado o vencido). */
public record EventoConsentimiento(UUID idEvento, String tipoEvento, int version, Instant ocurridoEn,
                                   UUID consentimientoId, UUID titularId, BancoId bancoId, String finalidad,
                                   Set<String> alcance, String estado, LocalDate vigenteHasta, String motivo) {

    public static final String OTORGADO = "ConsentimientoOtorgado";
    public static final String REVOCADO = "ConsentimientoRevocado";
    public static final String VENCIDO = "ConsentimientoVencido";

    public boolean esOtorgado() {
        return OTORGADO.equals(tipoEvento);
    }

    /** REVOCADO o VENCIDO, según el tipo del evento. */
    public String estadoFinal() {
        return VENCIDO.equals(tipoEvento) ? "VENCIDO" : "REVOCADO";
    }

    public boolean esValido() {
        return idEvento != null && consentimientoId != null && titularId != null && bancoId != null
                && finalidad != null && alcance != null && !alcance.isEmpty() && vigenteHasta != null
                && (OTORGADO.equals(tipoEvento) || REVOCADO.equals(tipoEvento) || VENCIDO.equals(tipoEvento));
    }
}
