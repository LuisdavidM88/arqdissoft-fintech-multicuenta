package ec.udla.fintech.consentimiento.api;

import com.fasterxml.jackson.databind.JsonNode;
import ec.udla.fintech.consentimiento.aplicacion.DatosTitular;
import ec.udla.fintech.consentimiento.dominio.AccionAuditoria;
import ec.udla.fintech.consentimiento.dominio.Alcance;
import ec.udla.fintech.consentimiento.dominio.BancoId;
import ec.udla.fintech.consentimiento.dominio.EstadoConsentimiento;
import ec.udla.fintech.consentimiento.dominio.EstadoSolicitud;
import ec.udla.fintech.consentimiento.dominio.Finalidad;
import ec.udla.fintech.consentimiento.dominio.TipoSolicitud;
import ec.udla.fintech.consentimiento.persistencia.RegistroAuditoria;
import ec.udla.fintech.consentimiento.persistencia.Solicitud;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Cuerpos de petición y respuesta, con los mismos nombres que el contrato publicado en SwaggerHub. */
public final class Respuestas {

    private Respuestas() {
    }

    public record ConsentimientoCrear(
            @NotNull BancoId bancoId,
            @NotNull Finalidad finalidad,
            @NotEmpty List<@NotNull Alcance> alcance,
            @NotNull LocalDate vigenteHasta,
            @NotNull @AssertTrue(message = "el titular debe aceptar los términos") Boolean aceptaTerminos) {
    }

    public record Consentimiento(UUID id, BancoId bancoId, Finalidad finalidad, Set<Alcance> alcance,
                                 EstadoConsentimiento estado, Instant otorgadoEn, LocalDate vigenteHasta,
                                 Instant revocadoEn) {

        public static Consentimiento de(ec.udla.fintech.consentimiento.persistencia.Consentimiento c) {
            return new Consentimiento(c.getId(), c.getBancoId(), c.getFinalidad(), c.getAlcance(), c.getEstado(),
                    c.getOtorgadoEn(), c.getVigenteHasta(), c.getRevocadoEn());
        }
    }

    public record DatosTitularRespuesta(UUID titularId, String nombre, String correo, String telefono,
                                        List<Consentimiento> consentimientos, List<JsonNode> cuentas,
                                        Instant generadoEn) {

        public static DatosTitularRespuesta de(DatosTitular d) {
            return new DatosTitularRespuesta(d.titularId(), d.nombre(), d.correo(), d.telefono(),
                    d.consentimientos().stream().map(Consentimiento::de).toList(), d.cuentas(), d.generadoEn());
        }
    }

    public record DatosTitularCambio(
            @Size(min = 1, max = 80) String nombre,
            @Email @Size(max = 120) String correo,
            @Pattern(regexp = "^\\+?[0-9]{9,15}$") String telefono) {
    }

    public record SolicitudCrear(@NotNull TipoSolicitud tipo, @Size(max = 500) String motivo) {
    }

    public record SolicitudAtender(@NotNull EstadoSolicitud estado, @NotNull @Size(max = 500) String respuesta) {
    }

    public record SolicitudRespuesta(UUID id, UUID titularId, TipoSolicitud tipo, String motivo, EstadoSolicitud estado,
                                     Instant creadaEn, Instant atendidaEn, String respuesta) {

        public static SolicitudRespuesta de(Solicitud s) {
            return new SolicitudRespuesta(s.getId(), s.getTitularId(), s.getTipo(), s.getMotivo(), s.getEstado(),
                    s.getCreadaEn(), s.getAtendidaEn(), s.getRespuesta());
        }
    }

    public record RegistroAuditoriaRespuesta(UUID id, UUID titularId, String actor, AccionAuditoria accion,
                                             String recurso, Finalidad finalidad, String detalle, Instant fecha) {

        public static RegistroAuditoriaRespuesta de(RegistroAuditoria r) {
            return new RegistroAuditoriaRespuesta(r.getId(), r.getTitularId(), r.getActor(), r.getAccion(),
                    r.getRecurso(), r.getFinalidad(), r.getDetalle(), r.getFecha());
        }
    }

    public record Error(String codigo, String mensaje, String detalle, int status, String ruta, Instant fecha) {
    }
}
