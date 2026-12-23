package ec.udla.fintech.gateway.seguridad;

import jakarta.validation.constraints.NotEmpty;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.util.List;

/** Orígenes web que pueden llamar a la API desde el navegador (CORS). */
@Validated
@ConfigurationProperties(prefix = "gateway.seguridad")
public record PropiedadesSeguridad(@NotEmpty List<String> origenesWeb) {
}
