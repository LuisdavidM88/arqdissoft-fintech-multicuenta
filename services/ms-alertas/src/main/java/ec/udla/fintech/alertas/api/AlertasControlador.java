package ec.udla.fintech.alertas.api;

import ec.udla.fintech.alertas.aplicacion.ServicioAlertas;
import ec.udla.fintech.alertas.aplicacion.ServicioDispositivos;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/v1/alertas")
public class AlertasControlador {

    private final ServicioAlertas alertas;
    private final ServicioDispositivos dispositivos;

    public AlertasControlador(ServicioAlertas alertas, ServicioDispositivos dispositivos) {
        this.alertas = alertas;
        this.dispositivos = dispositivos;
    }

    /** Bandeja de alertas, de la más reciente a la más antigua. */
    @GetMapping
    public List<Respuestas.AlertaRespuesta> listar(@RequestHeader(name = Titular.CABECERA, required = false) String titular,
                                                   @RequestParam(required = false) Boolean leida,
                                                   @RequestParam(defaultValue = "1") int pagina,
                                                   @RequestParam(defaultValue = "25") int tamanoPagina) {
        return alertas.listar(Titular.desde(titular), leida, pagina, tamanoPagina).stream()
                .map(Respuestas.AlertaRespuesta::de).toList();
    }

    @PatchMapping("/{alertaId}")
    public Respuestas.AlertaRespuesta cambiar(@RequestHeader(name = Titular.CABECERA, required = false) String titular,
                                              @PathVariable UUID alertaId,
                                              @RequestBody Respuestas.AlertaCambio cambio) {
        return Respuestas.AlertaRespuesta.de(alertas.cambiar(Titular.desde(titular), alertaId, cambio.leida(),
                cambio.reconocida()));
    }

    @PostMapping("/dispositivos")
    public ResponseEntity<Respuestas.DispositivoRespuesta> registrarDispositivo(
            @RequestHeader(name = Titular.CABECERA, required = false) String titular,
            @Valid @RequestBody Respuestas.DispositivoCrear dispositivo) {
        return ResponseEntity.status(HttpStatus.CREATED).body(Respuestas.DispositivoRespuesta.de(
                dispositivos.registrar(Titular.desde(titular), dispositivo.plataforma(), dispositivo.tokenPush())));
    }
}
