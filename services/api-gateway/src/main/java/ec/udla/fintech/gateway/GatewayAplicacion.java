package ec.udla.fintech.gateway;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

import java.security.Security;

@SpringBootApplication
@ConfigurationPropertiesScan
public class GatewayAplicacion {

    public static void main(String[] args) {
        // Java recuerda 10 s que un nombre no existía; con 1 s el gateway vuelve a enrutar apenas regresa un servicio
        Security.setProperty("networkaddress.cache.negative.ttl", "1");
        SpringApplication.run(GatewayAplicacion.class, args);
    }
}
