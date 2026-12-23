package ec.udla.fintech.cuentas.seguridad;

import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthIndicator;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

@Configuration
public class ConfiguracionProteccion {

    @Bean
    ClienteVault clienteVault(PropiedadesVault propiedades) {
        return new ClienteVault(propiedades);
    }

    @Bean
    ProtectorNumeroCuenta protectorNumeroCuenta(ClienteVault cliente, PropiedadesVault propiedades) {
        return new ProtectorVault(cliente, propiedades.claveNumero(), propiedades.claveHuella());
    }

    /** Aparece como "vault" en /actuator/health. */
    @Bean
    HealthIndicator vaultHealthIndicator(ClienteVault cliente) {
        return () -> cliente.disponible() ? Health.up().build() : Health.down().build();
    }

    @Bean
    Clock reloj() {
        return Clock.systemUTC();
    }
}
