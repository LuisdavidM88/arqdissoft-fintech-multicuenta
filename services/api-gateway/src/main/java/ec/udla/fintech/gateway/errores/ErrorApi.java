package ec.udla.fintech.gateway.errores;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.Instant;

/** Esquema Error del contrato: el gateway responde los errores con el mismo formato que los microservicios. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ErrorApi(String codigo, String mensaje, String detalle, int status, String ruta, Instant fecha) {
}
