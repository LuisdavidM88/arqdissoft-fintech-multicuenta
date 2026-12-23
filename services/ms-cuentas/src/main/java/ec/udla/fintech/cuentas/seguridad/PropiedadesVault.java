package ec.udla.fintech.cuentas.seguridad;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

/** Conexión con Vault. El servicio solo conoce su identidad (AppRole) y el nombre de las claves, nunca las claves. */
@Validated
@ConfigurationProperties(prefix = "cuentas.vault")
public record PropiedadesVault(@NotBlank String url, @NotBlank String roleId, @NotBlank String secretId,
                               @NotBlank String claveNumero, @NotBlank String claveHuella,
                               @NotNull Duration tiempoConexion, @NotNull Duration tiempoLectura) {
}
