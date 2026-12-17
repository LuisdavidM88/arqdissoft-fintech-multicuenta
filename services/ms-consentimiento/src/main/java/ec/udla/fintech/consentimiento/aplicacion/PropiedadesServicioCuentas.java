package ec.udla.fintech.consentimiento.aplicacion;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;

@ConfigurationProperties(prefix = "servicios.cuentas")
public record PropiedadesServicioCuentas(
        @DefaultValue("http://localhost:8081") String url,
        @DefaultValue("1s") Duration tiempoConexion,
        @DefaultValue("2s") Duration tiempoLectura) {
}
