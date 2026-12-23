package ec.udla.fintech.gateway.errores;

import ec.udla.fintech.gateway.filtros.IdentidadFiltro;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.gateway.support.ServerWebExchangeUtils;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ServerWebExchange;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

/** Respuesta cuando un microservicio no contesta o su circuito está abierto. Solo se llega por reenvío interno. */
@RestController
public class RespaldoControlador {

    private static final Logger LOG = LoggerFactory.getLogger(RespaldoControlador.class);

    @RequestMapping("/respaldo/{servicio}")
    ResponseEntity<ErrorApi> respaldo(@PathVariable String servicio, ServerWebExchange intercambio) {
        Throwable causa = intercambio.getAttribute(ServerWebExchangeUtils.CIRCUITBREAKER_EXECUTION_EXCEPTION_ATTR);
        LOG.warn("El servicio de {} no está disponible: {}", servicio, causa == null ? "sin detalle" : causa.toString());
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .header(HttpHeaders.RETRY_AFTER, "10")
                .body(new ErrorApi("SERVICIO_NO_DISPONIBLE",
                        "Esta parte de la plataforma no está disponible en este momento. Intenta más tarde.", servicio,
                        HttpStatus.SERVICE_UNAVAILABLE.value(), intercambio.getAttributeOrDefault(IdentidadFiltro.RUTA_ORIGINAL,
                                intercambio.getRequest().getPath().value()),
                        Instant.now().truncatedTo(ChronoUnit.SECONDS)));
    }
}
