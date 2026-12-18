package ec.udla.fintech.alertas.api;

import ec.udla.fintech.alertas.aplicacion.ServicioReglas;
import ec.udla.fintech.alertas.persistencia.Regla;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/v1/reglas")
public class ReglasControlador {

    private final ServicioReglas reglas;

    public ReglasControlador(ServicioReglas reglas) {
        this.reglas = reglas;
    }

    @GetMapping
    public List<Respuestas.ReglaRespuesta> listar(@RequestHeader(name = Titular.CABECERA, required = false) String titular) {
        return reglas.listar(Titular.desde(titular)).stream().map(Respuestas.ReglaRespuesta::de).toList();
    }

    @PostMapping
    public ResponseEntity<Respuestas.ReglaRespuesta> crear(
            @RequestHeader(name = Titular.CABECERA, required = false) String titular,
            @Valid @RequestBody Respuestas.ReglaCrear regla) {
        Regla creada = reglas.crear(Titular.desde(titular), configuracion(regla));
        return ResponseEntity.created(URI.create("/v1/reglas/" + creada.getId())).body(Respuestas.ReglaRespuesta.de(creada));
    }

    @PutMapping("/{reglaId}")
    public Respuestas.ReglaRespuesta reemplazar(@RequestHeader(name = Titular.CABECERA, required = false) String titular,
                                                @PathVariable UUID reglaId,
                                                @Valid @RequestBody Respuestas.ReglaCrear regla) {
        return Respuestas.ReglaRespuesta.de(reglas.reemplazar(Titular.desde(titular), reglaId, configuracion(regla)));
    }

    @DeleteMapping("/{reglaId}")
    public ResponseEntity<Void> eliminar(@RequestHeader(name = Titular.CABECERA, required = false) String titular,
                                         @PathVariable UUID reglaId) {
        reglas.eliminar(Titular.desde(titular), reglaId);
        return ResponseEntity.noContent().build();
    }

    private static ServicioReglas.ConfiguracionRegla configuracion(Respuestas.ReglaCrear r) {
        return new ServicioReglas.ConfiguracionRegla(r.tipo(), r.montoMaximo(), r.horaDesde(), r.horaHasta(),
                r.canales(), r.activa());
    }
}
