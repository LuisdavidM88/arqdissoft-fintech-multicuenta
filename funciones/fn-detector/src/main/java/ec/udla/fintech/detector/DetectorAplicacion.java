package ec.udla.fintech.detector;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.context.annotation.Bean;
import org.springframework.messaging.Message;

import java.time.Clock;
import java.util.function.Function;

/**
 * Función detectora de movimientos inusuales (FaaS con Spring Cloud Function).
 *
 * <p>La lógica es un solo componente sin estado ({@link Detector}) con dos disparadores:
 * <ul>
 *   <li>RabbitMQ (Spring Cloud Stream): detectarMovimientoInusual publica MovimientoInusual o no publica nada;</li>
 *   <li>HTTP (POST /evaluarMovimiento): responde siempre si el movimiento es inusual, como un disparador HTTP de
 *       AWS Lambda.</li>
 * </ul>
 * Con el adaptador de Spring Cloud Function para AWS se despliega en Lambda sin cambiar la lógica.
 */
@SpringBootApplication
@ConfigurationPropertiesScan
public class DetectorAplicacion {

    public static void main(String[] args) {
        SpringApplication.run(DetectorAplicacion.class, args);
    }

    @Bean
    Clock reloj() {
        return Clock.systemUTC();
    }

    @Bean
    public Function<MovimientoNuevo, Message<MovimientoInusual>> detectarMovimientoInusual(Detector detector) {
        return movimiento -> detector.evaluar(movimiento).map(MovimientoInusual::comoMensaje).orElse(null);
    }

    @Bean
    public Function<MovimientoNuevo, ResultadoDeteccion> evaluarMovimiento(Detector detector) {
        return movimiento -> detector.evaluar(movimiento)
                .map(evento -> new ResultadoDeteccion(true, evento))
                .orElseGet(() -> new ResultadoDeteccion(false, null));
    }
}
