package ec.udla.fintech.cuentas;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.scheduling.annotation.EnableScheduling;

import java.security.Security;

@SpringBootApplication
@EnableScheduling
@ConfigurationPropertiesScan
public class CuentasAplicacion {

    public static void main(String[] args) {
        // Java recuerda 10 s que un nombre no existía; con 1 s el servicio se recupera apenas vuelve Vault o Redis
        Security.setProperty("networkaddress.cache.negative.ttl", "1");
        SpringApplication.run(CuentasAplicacion.class, args);
    }
}
