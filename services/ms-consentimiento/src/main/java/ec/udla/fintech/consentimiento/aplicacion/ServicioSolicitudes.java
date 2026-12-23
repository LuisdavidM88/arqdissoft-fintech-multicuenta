package ec.udla.fintech.consentimiento.aplicacion;

import ec.udla.fintech.consentimiento.dominio.AccionAuditoria;
import ec.udla.fintech.consentimiento.dominio.EstadoSolicitud;
import ec.udla.fintech.consentimiento.dominio.TipoSolicitud;
import ec.udla.fintech.consentimiento.persistencia.CuentaAccesoPorBorrar;
import ec.udla.fintech.consentimiento.persistencia.CuentaAccesoPorBorrarRepositorio;
import ec.udla.fintech.consentimiento.persistencia.LlaveIdempotencia;
import ec.udla.fintech.consentimiento.persistencia.LlaveIdempotenciaRepositorio;
import ec.udla.fintech.consentimiento.persistencia.PerfilTitularRepositorio;
import ec.udla.fintech.consentimiento.persistencia.Solicitud;
import ec.udla.fintech.consentimiento.persistencia.SolicitudRepositorio;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Solicitudes de eliminación u oposición: las registra el cliente y las atiende el analista de soporte. */
@Service
public class ServicioSolicitudes {

    static final String OPERACION_CREAR = "crear-solicitud";

    private final SolicitudRepositorio solicitudes;
    private final PerfilTitularRepositorio perfiles;
    private final CuentaAccesoPorBorrarRepositorio cuentasAcceso;
    private final LlaveIdempotenciaRepositorio llaves;
    private final ServicioConsentimientos consentimientos;
    private final ServicioAuditoria auditoria;
    private final Clock reloj;

    public ServicioSolicitudes(SolicitudRepositorio solicitudes, PerfilTitularRepositorio perfiles,
                               CuentaAccesoPorBorrarRepositorio cuentasAcceso,
                               LlaveIdempotenciaRepositorio llaves, ServicioConsentimientos consentimientos,
                               ServicioAuditoria auditoria, Clock reloj) {
        this.solicitudes = solicitudes;
        this.perfiles = perfiles;
        this.cuentasAcceso = cuentasAcceso;
        this.llaves = llaves;
        this.consentimientos = consentimientos;
        this.auditoria = auditoria;
        this.reloj = reloj;
    }

    @Transactional
    public Solicitud crear(Usuario usuario, TipoSolicitud tipo, String motivo, UUID llave) {
        UUID idLlave = llave == null ? null : LlaveIdempotencia.identificador(usuario.id(), OPERACION_CREAR, llave);
        if (idLlave != null) {
            Optional<Solicitud> original = llaves.findById(idLlave).flatMap(l -> solicitudes.findById(l.getRecursoId()));
            if (original.isPresent()) {
                return original.get();
            }
        }
        if (tipo == null) {
            throw new IllegalArgumentException("tipo es obligatorio");
        }
        Instant ahora = reloj.instant();
        Solicitud solicitud = solicitudes.save(Solicitud.recibir(usuario.id(), tipo, motivo, ahora));
        auditoria.registrar(usuario.id(), usuario.actor(), AccionAuditoria.CREACION, "solicitud/" + tipo, null, null);
        if (idLlave != null) {
            llaves.save(LlaveIdempotencia.de(idLlave, solicitud.getId(), ahora));
        }
        return solicitud;
    }

    /** El cliente ve sus solicitudes; el analista de soporte ve todas. */
    @Transactional(readOnly = true)
    public List<Solicitud> listar(Usuario usuario, EstadoSolicitud estado, int pagina, int tamanoPagina) {
        Pageable paginacion = Paginacion.de(pagina, tamanoPagina);
        if (usuario.esSoporte()) {
            return (estado == null
                    ? solicitudes.findAllByOrderByCreadaEnDesc(paginacion)
                    : solicitudes.findByEstadoOrderByCreadaEnDesc(estado, paginacion)).getContent();
        }
        return (estado == null
                ? solicitudes.findByTitularIdOrderByCreadaEnDesc(usuario.id(), paginacion)
                : solicitudes.findByTitularIdAndEstadoOrderByCreadaEnDesc(usuario.id(), estado, paginacion)).getContent();
    }

    /**
     * Atiende una solicitud. Una eliminación ATENDIDA revoca todos los consentimientos vigentes del titular
     * (el servicio de cuentas borra sus cuentas y movimientos), elimina sus datos de contacto y deja
     * pedido el borrado de su usuario en Keycloak.
     */
    @Transactional
    public Solicitud atender(Usuario usuario, UUID solicitudId, EstadoSolicitud nuevoEstado, String respuesta) {
        if (!usuario.esSoporte()) {
            throw new SinPermisoException("Solo el rol soporte puede atender solicitudes.");
        }
        Solicitud solicitud = solicitudes.findById(solicitudId)
                .orElseThrow(() -> new RecursoNoEncontradoException("No existe la solicitud " + solicitudId));
        if (solicitud.getEstado().esFinal()) {
            throw new ConflictoException("SOLICITUD_CERRADA", "La solicitud ya fue " + solicitud.getEstado() + ".");
        }
        if (nuevoEstado == null || !solicitud.getEstado().puedePasarA(nuevoEstado)) {
            throw new ConflictoException("CAMBIO_NO_PERMITIDO",
                    "No se puede pasar de " + solicitud.getEstado() + " a " + nuevoEstado + ".");
        }
        Instant ahora = reloj.instant();
        solicitud.cambiarEstado(nuevoEstado, respuesta, usuario.actor(), ahora);
        UUID titularId = solicitud.getTitularId();
        auditoria.registrar(titularId, usuario.actor(), AccionAuditoria.MODIFICACION, "solicitud/" + solicitud.getId(),
                null, "Estado: " + nuevoEstado);
        if (nuevoEstado == EstadoSolicitud.ATENDIDA && solicitud.getTipo() == TipoSolicitud.ELIMINACION) {
            int revocados = consentimientos.revocarTodos(titularId, usuario.actor(),
                    ServicioConsentimientos.MOTIVO_SOLICITUD_ELIMINACION);
            perfiles.findById(titularId).ifPresent(p -> p.anonimizar(ahora));
            cuentasAcceso.save(CuentaAccesoPorBorrar.de(titularId, ahora));
            auditoria.registrar(titularId, usuario.actor(), AccionAuditoria.ELIMINACION,
                    ServicioTitular.RECURSO_DATOS_PERSONALES, null,
                    "Datos de contacto eliminados; consentimientos revocados: " + revocados);
        }
        return solicitud;
    }
}
