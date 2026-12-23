package ec.udla.fintech.gateway.errores;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.time.Clock;
import java.time.temporal.ChronoUnit;

/** Escribe una respuesta de error en JSON y termina la petición. */
@Component
public class EscritorErrores {

    private final ObjectMapper json;
    private final Clock reloj = Clock.systemUTC();

    public EscritorErrores(ObjectMapper json) {
        this.json = json;
    }

    public Mono<Void> escribir(ServerWebExchange intercambio, HttpStatusCode estado, String codigo, String mensaje) {
        ServerHttpResponse respuesta = intercambio.getResponse();
        if (respuesta.isCommitted()) {
            return Mono.empty();
        }
        ErrorApi error = new ErrorApi(codigo, mensaje, null, estado.value(),
                intercambio.getRequest().getPath().value(), reloj.instant().truncatedTo(ChronoUnit.SECONDS));
        respuesta.setStatusCode(estado);
        respuesta.getHeaders().setContentType(MediaType.APPLICATION_JSON);
        try {
            return respuesta.writeWith(Mono.just(respuesta.bufferFactory().wrap(json.writeValueAsBytes(error))));
        } catch (JsonProcessingException e) {
            return Mono.error(e);
        }
    }
}
