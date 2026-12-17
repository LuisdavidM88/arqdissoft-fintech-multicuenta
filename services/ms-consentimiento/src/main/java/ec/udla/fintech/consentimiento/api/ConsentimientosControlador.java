package ec.udla.fintech.consentimiento.api;

import ec.udla.fintech.consentimiento.aplicacion.ServicioConsentimientos;
import ec.udla.fintech.consentimiento.aplicacion.Usuario;
import ec.udla.fintech.consentimiento.dominio.EstadoConsentimiento;
import ec.udla.fintech.consentimiento.persistencia.Consentimiento;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/v1/consentimientos")
public class ConsentimientosControlador {

    private final ServicioConsentimientos servicio;

    public ConsentimientosControlador(ServicioConsentimientos servicio) {
        this.servicio = servicio;
    }

    @GetMapping
    public List<Respuestas.Consentimiento> listar(
            @RequestHeader(name = Identidad.CABECERA_TITULAR, required = false) String titular,
            @RequestHeader(name = Identidad.CABECERA_ROL, required = false) String rol,
            @RequestParam(required = false) EstadoConsentimiento estado) {
        Usuario usuario = Identidad.desde(titular, rol);
        return servicio.listar(usuario.id(), estado).stream().map(Respuestas.Consentimiento::de).toList();
    }

    @PostMapping
    public ResponseEntity<Respuestas.Consentimiento> otorgar(
            @RequestHeader(name = Identidad.CABECERA_TITULAR, required = false) String titular,
            @RequestHeader(name = Identidad.CABECERA_ROL, required = false) String rol,
            @RequestHeader(name = Identidad.CABECERA_IDEMPOTENCIA, required = false) String llave,
            @Valid @RequestBody Respuestas.ConsentimientoCrear solicitud) {
        Usuario usuario = Identidad.desde(titular, rol);
        Consentimiento c = servicio.otorgar(usuario, solicitud.bancoId(), solicitud.finalidad(), solicitud.alcance(),
                solicitud.vigenteHasta(), solicitud.aceptaTerminos(), Identidad.llave(llave));
        return ResponseEntity.created(URI.create("/v1/consentimientos/" + c.getId()))
                .body(Respuestas.Consentimiento.de(c));
    }

    @GetMapping("/{consentimientoId}")
    public Respuestas.Consentimiento obtener(
            @RequestHeader(name = Identidad.CABECERA_TITULAR, required = false) String titular,
            @RequestHeader(name = Identidad.CABECERA_ROL, required = false) String rol,
            @PathVariable UUID consentimientoId) {
        return Respuestas.Consentimiento.de(servicio.obtener(Identidad.desde(titular, rol).id(), consentimientoId));
    }

    /** 202: la revocación queda registrada y el borrado de datos en el servicio de cuentas sigue de forma asíncrona. */
    @DeleteMapping("/{consentimientoId}")
    public ResponseEntity<Respuestas.Consentimiento> revocar(
            @RequestHeader(name = Identidad.CABECERA_TITULAR, required = false) String titular,
            @RequestHeader(name = Identidad.CABECERA_ROL, required = false) String rol,
            @PathVariable UUID consentimientoId) {
        Consentimiento c = servicio.revocar(Identidad.desde(titular, rol), consentimientoId);
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(Respuestas.Consentimiento.de(c));
    }
}
