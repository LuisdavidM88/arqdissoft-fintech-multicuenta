package ec.udla.fintech.notificador;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.context.annotation.Bean;

import java.util.function.Consumer;

/**
 * Función notificadora (FaaS con Spring Cloud Function): recibe AlertaCreada y la entrega por push y por correo.
 * Se dispara desde RabbitMQ o por HTTP (POST /notificarAlerta) y no guarda estado.
 */
@SpringBootApplication
@ConfigurationPropertiesScan
public class NotificadorAplicacion {

    public static void main(String[] args) {
        SpringApplication.run(NotificadorAplicacion.class, args);
    }

    @Bean
    public Consumer<AlertaCreada> notificarAlerta(Notificador notificador) {
        return notificador::notificar;
    }
}
