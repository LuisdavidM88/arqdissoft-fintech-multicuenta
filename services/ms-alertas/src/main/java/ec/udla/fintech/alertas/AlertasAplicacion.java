package ec.udla.fintech.alertas;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.scheduling.annotation.EnableScheduling;

import java.time.Clock;

@SpringBootApplication
@EnableScheduling
public class AlertasAplicacion {

    public static void main(String[] args) {
        SpringApplication.run(AlertasAplicacion.class, args);
    }

    @Bean
    Clock reloj() {
        return Clock.systemUTC();
    }
}
