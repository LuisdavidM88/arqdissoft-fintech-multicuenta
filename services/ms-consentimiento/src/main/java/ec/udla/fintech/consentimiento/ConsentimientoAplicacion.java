package ec.udla.fintech.consentimiento;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.context.annotation.Bean;
import org.springframework.scheduling.annotation.EnableScheduling;

import java.time.Clock;

@SpringBootApplication
@ConfigurationPropertiesScan
@EnableScheduling
public class ConsentimientoAplicacion {

    public static void main(String[] args) {
        SpringApplication.run(ConsentimientoAplicacion.class, args);
    }

    @Bean
    Clock reloj() {
        return Clock.systemUTC();
    }
}
