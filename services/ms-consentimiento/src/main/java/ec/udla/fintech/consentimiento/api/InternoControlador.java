package ec.udla.fintech.consentimiento.api;

import ec.udla.fintech.consentimiento.aplicacion.ContactoTitular;
import ec.udla.fintech.consentimiento.aplicacion.ServicioTitular;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * Endpoints para otros componentes de la plataforma. El API Gateway no enruta /internal, así que solo son
 * accesibles dentro de la red de servicios.
 */
@RestController
@RequestMapping("/internal/v1")
public class InternoControlador {

    static final String CABECERA_SERVICIO = "X-Servicio";

    private final ServicioTitular titulares;

    public InternoControlador(ServicioTitular titulares) {
        this.titulares = titulares;
    }

    /** Contacto para notificar una alerta; 404 si el titular no registró un correo. */
    @GetMapping("/titulares/{titularId}/contacto")
    public ResponseEntity<ContactoTitular> contacto(@PathVariable UUID titularId,
                                                    @RequestHeader(name = CABECERA_SERVICIO, required = false) String servicio) {
        if (servicio == null || !servicio.matches("[a-z][a-z0-9-]{2,40}")) {
            throw new IllegalArgumentException("X-Servicio debe identificar al servicio que consulta");
        }
        return ResponseEntity.of(titulares.contactoParaAlerta(titularId, servicio));
    }
}
