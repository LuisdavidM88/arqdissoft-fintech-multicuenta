package ec.udla.fintech.cuentas;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class CuentasAplicacion {

    public static void main(String[] args) {
        SpringApplication.run(CuentasAplicacion.class, args);
    }
}
