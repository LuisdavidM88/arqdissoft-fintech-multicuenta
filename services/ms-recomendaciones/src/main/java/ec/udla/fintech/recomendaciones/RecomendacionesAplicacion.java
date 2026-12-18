package ec.udla.fintech.recomendaciones;

import java.time.Clock;
import java.time.ZoneId;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.context.annotation.Bean;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Servicio de recomendaciones: tablero de gastos y recomendaciones de ahorro calculadas a partir de MovimientoNuevo. */
@SpringBootApplication
@EnableScheduling
@ConfigurationPropertiesScan
public class RecomendacionesAplicacion {

    public static final ZoneId ZONA = ZoneId.of("America/Guayaquil");

    public static void main(String[] args) {
        SpringApplication.run(RecomendacionesAplicacion.class, args);
    }

    @Bean
    Clock reloj() {
        return Clock.system(ZONA);
    }
}
