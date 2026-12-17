package ec.udla.fintech.consentimiento.eventos;

import ec.udla.fintech.consentimiento.dominio.Alcance;
import ec.udla.fintech.consentimiento.dominio.BancoId;
import ec.udla.fintech.consentimiento.dominio.EstadoConsentimiento;
import ec.udla.fintech.consentimiento.dominio.Finalidad;
import ec.udla.fintech.consentimiento.persistencia.Consentimiento;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Set;
import java.util.UUID;

/**
 * Evento de cambio de un consentimiento (otorgado, revocado o vencido). No lleva datos personales: solo
 * identificadores, el banco, la finalidad y el alcance.
 *
 * @param motivo TITULAR, SOLICITUD_ELIMINACION o VIGENCIA_TERMINADA; null al otorgar
 */
public record EventoConsentimiento(UUID idEvento, String tipoEvento, int version, Instant ocurridoEn,
                                   UUID consentimientoId, UUID titularId, BancoId bancoId, Finalidad finalidad,
                                   Set<Alcance> alcance, EstadoConsentimiento estado, LocalDate vigenteHasta,
                                   String motivo) {

    public static final String OTORGADO = "ConsentimientoOtorgado";
    public static final String REVOCADO = "ConsentimientoRevocado";
    public static final String VENCIDO = "ConsentimientoVencido";

    public static EventoConsentimiento de(String tipo, Consentimiento c, String motivo, Instant ahora) {
        return new EventoConsentimiento(UUID.randomUUID(), tipo, 1, ahora, c.getId(), c.getTitularId(),
                c.getBancoId(), c.getFinalidad(), c.getAlcance(), c.getEstado(), c.getVigenteHasta(), motivo);
    }

    /** consentimiento.otorgado, consentimiento.revocado o consentimiento.vencido */
    public String claveEnrutamiento() {
        return switch (tipoEvento) {
            case OTORGADO -> "consentimiento.otorgado";
            case REVOCADO -> "consentimiento.revocado";
            case VENCIDO -> "consentimiento.vencido";
            default -> throw new IllegalStateException("Tipo de evento desconocido: " + tipoEvento);
        };
    }
}
