package ec.udla.fintech.cuentas.seguridad;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

@Configuration
public class ConfiguracionProteccion {

    @Bean
    ProtectorNumeroCuenta protectorNumeroCuenta(PropiedadesProteccion propiedades) {
        return new ProtectorAesGcm(propiedades.claveCifrado(), propiedades.claveHuella());
    }

    @Bean
    Clock reloj() {
        return Clock.systemUTC();
    }
}
