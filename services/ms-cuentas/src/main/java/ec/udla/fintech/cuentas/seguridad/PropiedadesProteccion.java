package ec.udla.fintech.cuentas.seguridad;

import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/** Claves en Base64 (32 bytes cada una). Se entregan por variables de entorno, nunca en el código. */
@Validated
@ConfigurationProperties(prefix = "cuentas.proteccion")
public record PropiedadesProteccion(@NotBlank String claveCifrado, @NotBlank String claveHuella) {
}
