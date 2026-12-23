package ec.udla.fintech.cuentas.api;

import ec.udla.fintech.cuentas.aplicacion.Idempotencia;
import ec.udla.fintech.cuentas.aplicacion.ServicioSincronizacion;
import ec.udla.fintech.cuentas.persistencia.Sincronizacion;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.UUID;

@RestController
@RequestMapping("/v1/sincronizaciones")
public class SincronizacionesControlador {

    private final ServicioSincronizacion servicio;
    private final Idempotencia idempotencia;

    public SincronizacionesControlador(ServicioSincronizacion servicio, Idempotencia idempotencia) {
        this.servicio = servicio;
        this.idempotencia = idempotencia;
    }

    /**
     * Sincroniza las cuentas del titular. Responde 202 con el estado por banco: si un banco está caído el
     * resultado es PARCIAL y los demás bancos se sincronizan igual.
     */
    @PostMapping
    public ResponseEntity<Respuestas.SincronizacionRespuesta> sincronizar(
            @RequestHeader(name = Titular.CABECERA, required = false) String titular,
            @RequestHeader(name = Titular.IDEMPOTENCIA, required = false) UUID llave,
            @RequestBody(required = false) Respuestas.SincronizacionCrear solicitud) {
        UUID titularId = Titular.desde(titular);
        Sincronizacion s = idempotencia.ejecutar(titularId, "sincronizar", llave,
                id -> servicio.buscar(titularId, id),
                () -> servicio.sincronizarTitular(titularId, solicitud != null ? solicitud.bancos() : null),
                Sincronizacion::getId);
        return ResponseEntity.status(HttpStatus.ACCEPTED)
                .location(URI.create("/v1/sincronizaciones/" + s.getId()))
                .body(Respuestas.SincronizacionRespuesta.de(s));
    }

    @GetMapping("/{sincronizacionId}")
    public Respuestas.SincronizacionRespuesta obtener(
            @RequestHeader(name = Titular.CABECERA, required = false) String titular,
            @PathVariable UUID sincronizacionId) {
        return Respuestas.SincronizacionRespuesta.de(servicio.obtener(Titular.desde(titular), sincronizacionId));
    }
}
