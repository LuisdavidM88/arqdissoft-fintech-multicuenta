package ec.udla.fintech.gateway.errores;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.web.reactive.error.ErrorWebExceptionHandler;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationServiceException;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

/** Errores propios del gateway (ruta que no existe, fallo inesperado) con el esquema Error y sin detalles internos. */
@Component
@Order(-2)
public class ManejadorErrores implements ErrorWebExceptionHandler {

    private static final Logger LOG = LoggerFactory.getLogger(ManejadorErrores.class);

    private final EscritorErrores escritor;

    public ManejadorErrores(EscritorErrores escritor) {
        this.escritor = escritor;
    }

    @Override
    public Mono<Void> handle(ServerWebExchange intercambio, Throwable error) {
        if (intercambio.getResponse().isCommitted()) {
            return Mono.error(error);
        }
        if (error instanceof AuthenticationServiceException) {
            // No se pudieron pedir las claves públicas a Keycloak: el token no está mal, falta el servicio
            LOG.warn("No se puede validar el token: {}", error.getMessage());
            intercambio.getResponse().getHeaders().set(HttpHeaders.RETRY_AFTER, "10");
            return escritor.escribir(intercambio, HttpStatus.SERVICE_UNAVAILABLE, "SERVICIO_NO_DISPONIBLE",
                    "El inicio de sesión no está disponible en este momento. Intenta más tarde.");
        }
        if (error instanceof ResponseStatusException conEstado) {
            if (conEstado.getStatusCode().isSameCodeAs(HttpStatus.NOT_FOUND)) {
                return escritor.escribir(intercambio, HttpStatus.NOT_FOUND, "NO_EXISTE", "El recurso no existe.");
            }
            if (conEstado.getStatusCode().is4xxClientError()) {
                return escritor.escribir(intercambio, conEstado.getStatusCode(), "SOLICITUD_INVALIDA",
                        "No se pudo procesar la solicitud.");
            }
        }
        LOG.error("Error al atender {} {}", intercambio.getRequest().getMethod(),
                intercambio.getRequest().getPath().value(), error);
        return escritor.escribir(intercambio, HttpStatus.INTERNAL_SERVER_ERROR, "ERROR_INTERNO",
                "Ocurrió un error inesperado. Intenta más tarde.");
    }
}
