package ec.udla.fintech.consentimiento.aplicacion;

import ec.udla.fintech.consentimiento.dominio.AccionAuditoria;
import ec.udla.fintech.consentimiento.dominio.Alcance;
import ec.udla.fintech.consentimiento.dominio.BancoId;
import ec.udla.fintech.consentimiento.dominio.EstadoConsentimiento;
import ec.udla.fintech.consentimiento.dominio.Finalidad;
import ec.udla.fintech.consentimiento.eventos.BandejaSalida;
import ec.udla.fintech.consentimiento.eventos.EventoConsentimiento;
import ec.udla.fintech.consentimiento.persistencia.Consentimiento;
import ec.udla.fintech.consentimiento.persistencia.ConsentimientoRepositorio;
import ec.udla.fintech.consentimiento.persistencia.LlaveIdempotencia;
import ec.udla.fintech.consentimiento.persistencia.LlaveIdempotenciaRepositorio;
import ec.udla.fintech.consentimiento.persistencia.PerfilTitular;
import ec.udla.fintech.consentimiento.persistencia.PerfilTitularRepositorio;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Casos de uso de los consentimientos. Cada cambio se audita y su evento se guarda en la bandeja de salida
 * dentro de la misma transacción.
 */
@Service
public class ServicioConsentimientos {

    static final String OPERACION_OTORGAR = "otorgar-consentimiento";
    public static final String MOTIVO_TITULAR = "TITULAR";
    public static final String MOTIVO_SOLICITUD_ELIMINACION = "SOLICITUD_ELIMINACION";
    public static final String MOTIVO_VIGENCIA_TERMINADA = "VIGENCIA_TERMINADA";
    private static final int LOTE_VENCIMIENTO = 200;

    private final ConsentimientoRepositorio consentimientos;
    private final PerfilTitularRepositorio perfiles;
    private final LlaveIdempotenciaRepositorio llaves;
    private final ServicioAuditoria auditoria;
    private final BandejaSalida bandeja;
    private final Clock reloj;
    private final int vigenciaMaximaMeses;

    public ServicioConsentimientos(ConsentimientoRepositorio consentimientos, PerfilTitularRepositorio perfiles,
                                   LlaveIdempotenciaRepositorio llaves, ServicioAuditoria auditoria,
                                   BandejaSalida bandeja, Clock reloj,
                                   @Value("${consentimiento.vigencia-maxima-meses:12}") int vigenciaMaximaMeses) {
        this.consentimientos = consentimientos;
        this.perfiles = perfiles;
        this.llaves = llaves;
        this.auditoria = auditoria;
        this.bandeja = bandeja;
        this.reloj = reloj;
        this.vigenciaMaximaMeses = vigenciaMaximaMeses;
    }

    /**
     * Otorga un consentimiento específico. Con la misma Idempotency-Key devuelve el consentimiento original
     * en lugar de crear otro.
     */
    @Transactional
    public Consentimiento otorgar(Usuario usuario, BancoId banco, Finalidad finalidad, Collection<Alcance> alcance,
                                  LocalDate vigenteHasta, Boolean aceptaTerminos, UUID llave) {
        UUID idLlave = llave == null ? null : LlaveIdempotencia.identificador(usuario.id(), OPERACION_OTORGAR, llave);
        if (idLlave != null) {
            Optional<Consentimiento> original = llaves.findById(idLlave)
                    .flatMap(l -> consentimientos.findById(l.getRecursoId()));
            if (original.isPresent()) {
                return original.get();
            }
        }
        if (!Boolean.TRUE.equals(aceptaTerminos)) {
            throw new IllegalArgumentException("aceptaTerminos: el titular debe aceptar los términos");
        }
        if (banco == null || finalidad == null || alcance == null || alcance.isEmpty() || vigenteHasta == null) {
            throw new IllegalArgumentException("bancoId, finalidad, alcance y vigenteHasta son obligatorios");
        }
        LocalDate hoy = Fechas.hoy(reloj);
        if (!vigenteHasta.isAfter(hoy) || vigenteHasta.isAfter(hoy.plusMonths(vigenciaMaximaMeses))) {
            throw new IllegalArgumentException("vigenteHasta: debe ser posterior a hoy y como máximo "
                    + hoy.plusMonths(vigenciaMaximaMeses));
        }
        if (consentimientos.existsByTitularIdAndBancoIdAndFinalidadAndEstado(usuario.id(), banco, finalidad,
                EstadoConsentimiento.VIGENTE)) {
            throw new ConflictoException("CONSENTIMIENTO_YA_VIGENTE",
                    "Ya tienes un consentimiento vigente para ese banco y esa finalidad.");
        }
        Instant ahora = reloj.instant();
        if (!perfiles.existsById(usuario.id())) {
            perfiles.save(PerfilTitular.nuevo(usuario.id(), ahora));
        }
        Consentimiento consentimiento = consentimientos.saveAndFlush(
                Consentimiento.otorgar(usuario.id(), banco, finalidad, EnumSet.copyOf(alcance), vigenteHasta, ahora));
        auditoria.registrar(usuario.id(), usuario.actor(), AccionAuditoria.CREACION, recurso(consentimiento),
                finalidad, "Alcance " + consentimiento.getAlcance() + ", vigente hasta " + vigenteHasta);
        bandeja.guardar(EventoConsentimiento.de(EventoConsentimiento.OTORGADO, consentimiento, null, ahora));
        if (idLlave != null) {
            llaves.save(LlaveIdempotencia.de(idLlave, consentimiento.getId(), ahora));
        }
        return consentimiento;
    }

    @Transactional(readOnly = true)
    public List<Consentimiento> listar(UUID titularId, EstadoConsentimiento estado) {
        return estado == null
                ? consentimientos.findByTitularIdOrderByOtorgadoEnDesc(titularId)
                : consentimientos.findByTitularIdAndEstadoOrderByOtorgadoEnDesc(titularId, estado);
    }

    @Transactional(readOnly = true)
    public Consentimiento obtener(UUID titularId, UUID consentimientoId) {
        return consentimientos.findByIdAndTitularId(consentimientoId, titularId)
                .orElseThrow(() -> new RecursoNoEncontradoException("No existe el consentimiento " + consentimientoId));
    }

    /** Revocación por el titular: el servicio de cuentas borrará después los datos de ese banco. */
    @Transactional
    public Consentimiento revocar(Usuario usuario, UUID consentimientoId) {
        Consentimiento consentimiento = obtener(usuario.id(), consentimientoId);
        if (!consentimiento.estaVigente()) {
            throw new ConflictoException("CONSENTIMIENTO_NO_VIGENTE", "El consentimiento ya no está vigente.");
        }
        terminar(consentimiento, EventoConsentimiento.REVOCADO, usuario.actor(), MOTIVO_TITULAR, reloj.instant());
        return consentimiento;
    }

    /** Revoca todos los consentimientos vigentes del titular (solicitud de eliminación atendida). */
    @Transactional(propagation = Propagation.MANDATORY)
    public int revocarTodos(UUID titularId, String actor, String motivo) {
        List<Consentimiento> vigentes = consentimientos.findByTitularIdAndEstadoOrderByOtorgadoEnDesc(titularId,
                EstadoConsentimiento.VIGENTE);
        Instant ahora = reloj.instant();
        vigentes.forEach(c -> terminar(c, EventoConsentimiento.REVOCADO, actor, motivo, ahora));
        return vigentes.size();
    }

    /** Vence los consentimientos cuya fecha de vigencia ya pasó; devuelve cuántos venció. */
    @Transactional
    public int vencerVigentesAl(LocalDate hoy) {
        List<Consentimiento> vencidos = consentimientos.bloquearVencidos(hoy, LOTE_VENCIMIENTO);
        Instant ahora = reloj.instant();
        vencidos.forEach(c -> terminar(c, EventoConsentimiento.VENCIDO, ServicioAuditoria.ACTOR_SISTEMA,
                MOTIVO_VIGENCIA_TERMINADA, ahora));
        return vencidos.size();
    }

    private void terminar(Consentimiento consentimiento, String tipoEvento, String actor, String motivo, Instant ahora) {
        String detalle;
        if (EventoConsentimiento.VENCIDO.equals(tipoEvento)) {
            consentimiento.vencer();
            detalle = "Terminó la vigencia (" + consentimiento.getVigenteHasta() + ")";
        } else {
            consentimiento.revocar(ahora);
            detalle = "Motivo: " + motivo;
        }
        auditoria.registrar(consentimiento.getTitularId(), actor, AccionAuditoria.REVOCACION, recurso(consentimiento),
                consentimiento.getFinalidad(), detalle);
        bandeja.guardar(EventoConsentimiento.de(tipoEvento, consentimiento, motivo, ahora));
    }

    private static String recurso(Consentimiento consentimiento) {
        return "consentimiento/" + consentimiento.getBancoId();
    }
}
