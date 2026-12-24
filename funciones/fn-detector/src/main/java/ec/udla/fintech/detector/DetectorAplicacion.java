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
 * <p>La lógica es un solo componente sin estado ({@link Detector}) con tres disparadores:
 * <ul>
 *   <li>RabbitMQ (Spring Cloud Stream): detectarMovimientoInusual publica MovimientoInusual o no publica nada;</li>
 *   <li>HTTP (POST /evaluarMovimiento): responde siempre si el movimiento es inusual;</li>
 *   <li>AWS Lambda ({@link EjecucionLambda}): la misma imagen, invocada por la Runtime API de Lambda.</li>
 * </ul>
 */
@SpringBootApplication
@ConfigurationPropertiesScan
public class DetectorAplicacion {

    public static void main(String[] args) throws Exception {
        String lambda = System.getenv(EjecucionLambda.VARIABLE_API);
        if (lambda != null) {
            EjecucionLambda.iniciar(lambda);
        } else {
            SpringApplication.run(DetectorAplicacion.class, args);
        }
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
        return movimiento -> ResultadoDeteccion.de(detector.evaluar(movimiento));
    }
}
