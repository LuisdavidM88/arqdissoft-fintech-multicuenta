package ec.udla.fintech.recomendaciones.api;

import java.time.Clock;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.UUID;

import ec.udla.fintech.recomendaciones.aplicacion.ServicioRecomendaciones;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Grupo Tablero del contrato: recomendaciones de ahorro y gastos por categoría del titular autenticado. */
@RestController
@RequestMapping("/v1/tablero")
public class TableroControlador {

    private final ServicioRecomendaciones servicio;
    private final Clock reloj;

    public TableroControlador(ServicioRecomendaciones servicio, Clock reloj) {
        this.servicio = servicio;
        this.reloj = reloj;
    }

    @GetMapping("/recomendaciones")
    public List<Respuestas.RecomendacionRespuesta> recomendaciones(
            @RequestHeader(value = Titular.CABECERA, required = false) String titular) {
        return servicio.vigentes(Titular.desde(titular)).stream().map(Respuestas.RecomendacionRespuesta::de).toList();
    }

    @PatchMapping("/recomendaciones/{recomendacionId}")
    public Respuestas.RecomendacionRespuesta actualizar(
            @RequestHeader(value = Titular.CABECERA, required = false) String titular,
            @PathVariable UUID recomendacionId, @Valid @RequestBody Respuestas.RecomendacionCambio cambio) {
        return Respuestas.RecomendacionRespuesta.de(
                servicio.cambiarEstado(Titular.desde(titular), recomendacionId, cambio.estado()));
    }

    /** La cabecera X-Cache indica si la respuesta salió de Redis (HIT) o se calculó desde PostgreSQL (MISS). */
    @GetMapping("/gastos")
    public ResponseEntity<Respuestas.GastosMesRespuesta> gastos(
            @RequestHeader(value = Titular.CABECERA, required = false) String titular,
            @RequestParam(required = false) String mes) {
        UUID titularId = Titular.desde(titular);
        YearMonth periodo = mes == null ? YearMonth.now(reloj) : mesValido(mes);
        var consulta = servicio.gastosDelMes(titularId, periodo);
        return ResponseEntity.ok().header("X-Cache", consulta.desdeCache() ? "HIT" : "MISS")
                .body(Respuestas.GastosMesRespuesta.de(consulta.gastos()));
    }

    private static YearMonth mesValido(String mes) {
        if (!mes.matches("^[0-9]{4}-(0[1-9]|1[0-2])$")) {
            throw new IllegalArgumentException("mes: usa el formato AAAA-MM");
        }
        try {
            return YearMonth.parse(mes);
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("mes: usa el formato AAAA-MM");
        }
    }
}
