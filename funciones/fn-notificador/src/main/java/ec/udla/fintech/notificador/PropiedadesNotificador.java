package ec.udla.fintech.notificador;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;

@ConfigurationProperties(prefix = "notificador")
public record PropiedadesNotificador(
        @DefaultValue("Fintech Multicuenta <alertas@fintech-multicuenta.local>") String remitente,
        @DefaultValue Push push,
        @DefaultValue Consentimiento consentimiento,
        @DefaultValue("2s") Duration tiempoConexion,
        @DefaultValue("3s") Duration tiempoLectura) {

    public record Push(@DefaultValue("https://exp.host/--/api/v2/push/send") String url) {
    }

    public record Consentimiento(@DefaultValue("http://localhost:8082") String url) {
    }
}
