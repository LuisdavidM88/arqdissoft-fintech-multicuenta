package ec.udla.fintech.consentimiento.aplicacion;

import com.fasterxml.jackson.databind.JsonNode;
import ec.udla.fintech.consentimiento.dominio.AccionAuditoria;
import ec.udla.fintech.consentimiento.persistencia.ConsentimientoRepositorio;
import ec.udla.fintech.consentimiento.persistencia.PerfilTitular;
import ec.udla.fintech.consentimiento.persistencia.PerfilTitularRepositorio;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Derechos de acceso, portabilidad y rectificación. */
@Service
public class ServicioTitular {

    private static final String RECURSO_DATOS = "titular/datos";
    static final String RECURSO_DATOS_PERSONALES = "titular/datos-personales";

    private final PerfilTitularRepositorio perfiles;
    private final ConsentimientoRepositorio consentimientos;
    private final ClienteCuentas clienteCuentas;
    private final ServicioAuditoria auditoria;
    private final Clock reloj;

    public ServicioTitular(PerfilTitularRepositorio perfiles, ConsentimientoRepositorio consentimientos,
                           ClienteCuentas clienteCuentas, ServicioAuditoria auditoria, Clock reloj) {
        this.perfiles = perfiles;
        this.consentimientos = consentimientos;
        this.clienteCuentas = clienteCuentas;
        this.auditoria = auditoria;
        this.reloj = reloj;
    }

    /** Derecho de acceso (exportar=false) o de portabilidad (exportar=true); ambos quedan auditados. */
    public DatosTitular consultar(Usuario usuario, boolean exportar) {
        DatosTitular datos = armar(usuario);
        auditoria.registrar(usuario.id(), usuario.actor(),
                exportar ? AccionAuditoria.EXPORTACION : AccionAuditoria.CONSULTA, RECURSO_DATOS, null,
                datos.completos() ? null : "Respuesta parcial: el servicio de cuentas no respondió");
        return datos;
    }

    /** Derecho de rectificación: cambia solo los campos enviados. */
    @Transactional
    public void rectificar(Usuario usuario, String nombre, String correo, String telefono) {
        List<String> campos = new ArrayList<>();
        if (nombre != null) {
            campos.add("nombre");
        }
        if (correo != null) {
            campos.add("correo");
        }
        if (telefono != null) {
            campos.add("telefono");
        }
        if (campos.isEmpty()) {
            throw new IllegalArgumentException("Envía al menos uno de: nombre, correo, telefono");
        }
        Instant ahora = reloj.instant();
        PerfilTitular perfil = perfiles.findById(usuario.id()).orElseGet(() -> PerfilTitular.nuevo(usuario.id(), ahora));
        perfil.rectificar(nombre, correo, telefono, ahora);
        perfiles.save(perfil);
        auditoria.registrar(usuario.id(), usuario.actor(), AccionAuditoria.MODIFICACION, RECURSO_DATOS_PERSONALES,
                null, "Campos: " + String.join(", ", campos));
    }

    /**
     * Correo de contacto para que la función notificadora envíe una alerta. Solo sale el correo y el nombre
     * (minimización) y cada consulta queda en la auditoría del titular con el servicio que la hizo.
     */
    @Transactional
    public Optional<ContactoTitular> contactoParaAlerta(java.util.UUID titularId, String servicio) {
        Optional<PerfilTitular> perfil = perfiles.findById(titularId).filter(p -> p.getCorreo() != null);
        perfil.ifPresent(p -> auditoria.registrar(titularId, servicio, AccionAuditoria.CONSULTA, "titular/contacto",
                ec.udla.fintech.consentimiento.dominio.Finalidad.DETECTAR_MOVIMIENTOS_INUSUALES,
                "Correo para enviar una alerta"));
        return perfil.map(p -> new ContactoTitular(titularId, p.getNombre(), p.getCorreo()));
    }

    /** Arma la respuesta sin auditarla. La llamada al servicio de cuentas queda fuera de toda transacción. */
    public DatosTitular armar(Usuario usuario) {
        Optional<PerfilTitular> perfil = perfiles.findById(usuario.id());
        Optional<List<JsonNode>> cuentas = clienteCuentas.cuentasDe(usuario.id());
        return new DatosTitular(usuario.id(),
                perfil.map(PerfilTitular::getNombre).orElse(null),
                perfil.map(PerfilTitular::getCorreo).orElse(null),
                perfil.map(PerfilTitular::getTelefono).orElse(null),
                consentimientos.findByTitularIdOrderByOtorgadoEnDesc(usuario.id()),
                cuentas.orElse(null),
                reloj.instant());
    }
}
