package ec.udla.fintech.cuentas.integracion;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

/** Direcciones y credenciales de los bancos. Los secretos llegan por variables de entorno. */
@Validated
@ConfigurationProperties(prefix = "bancos")
public record PropiedadesBancos(
        @DefaultValue("2s") Duration tiempoConexion,
        @DefaultValue("3s") Duration tiempoLectura,
        @NotNull @Valid BancoA a,
        @NotNull @Valid BancoB b,
        @NotNull @Valid BancoC c) {

    public record BancoA(@NotBlank String url, @NotBlank String clientId, @NotBlank String clientSecret) {
    }

    public record BancoB(@NotBlank String url, @NotBlank String apiKey) {
    }

    public record BancoC(@NotBlank String url, @NotBlank String usuario, @NotBlank String clave) {
    }
}
