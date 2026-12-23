package ec.udla.fintech.consentimiento.aplicacion;

import ec.udla.fintech.consentimiento.dominio.AccionAuditoria;
import ec.udla.fintech.consentimiento.persistencia.CuentaAccesoPorBorrar;
import ec.udla.fintech.consentimiento.persistencia.CuentaAccesoPorBorrarRepositorio;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClientException;

/**
 * Último paso del derecho de eliminación: borra al usuario en Keycloak (nombre, correo, clave y sesiones). Si Keycloak
 * no responde, el pedido queda guardado y se intenta otra vez en la siguiente vuelta.
 */
@Component
public class BorradoCuentasAcceso {

    private static final Logger LOG = LoggerFactory.getLogger(BorradoCuentasAcceso.class);
    private static final int LOTE = 10;

    private final CuentaAccesoPorBorrarRepositorio pendientes;
    private final ClienteIdentidad identidad;
    private final ServicioAuditoria auditoria;

    public BorradoCuentasAcceso(CuentaAccesoPorBorrarRepositorio pendientes, ClienteIdentidad identidad,
                                ServicioAuditoria auditoria) {
        this.pendientes = pendientes;
        this.identidad = identidad;
        this.auditoria = auditoria;
    }

    @Scheduled(fixedDelayString = "${consentimiento.borrado-acceso.cada:5s}",
            initialDelayString = "${consentimiento.borrado-acceso.cada:5s}")
    @Transactional
    public void borrarPendientes() {
        for (CuentaAccesoPorBorrar pendiente : pendientes.bloquearPendientes(LOTE)) {
            try {
                identidad.borrarUsuario(pendiente.getTitularId());
            } catch (RestClientException e) {
                pendiente.registrarFallo(e.getMessage());
                LOG.warn("No se pudo borrar un usuario en Keycloak (intento {}); queda pendiente: {}",
                        pendiente.getIntentos(), e.getMessage());
                return;
            }
            pendientes.delete(pendiente);
            auditoria.registrar(pendiente.getTitularId(), ServicioAuditoria.ACTOR_SISTEMA, AccionAuditoria.ELIMINACION,
                    "titular/cuenta-de-acceso", null, "Usuario borrado del servicio de identidad");
        }
    }
}
