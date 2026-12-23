package ec.udla.fintech.consentimiento.aplicacion;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;

@ConfigurationProperties(prefix = "servicios.identidad")
public record PropiedadesServicioIdentidad(
        @DefaultValue("http://localhost:8180") String url,
        @DefaultValue("fintech") String realm,
        @DefaultValue("ms-consentimiento") String cliente,
        String secreto,
        @DefaultValue("1s") Duration tiempoConexion,
        @DefaultValue("5s") Duration tiempoLectura) {
}
