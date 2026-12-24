package ec.udla.fintech.detector;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.autoconfigure.jackson.JacksonAutoConfiguration;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Clock;
import java.util.Map;

/**
 * La misma función dentro de AWS Lambda. Lambda no llama al contenedor: el contenedor pide el siguiente evento a la
 * Runtime API y devuelve la respuesta, y mientras no hay eventos Lambda lo congela y no lo cobra.
 *
 * <p>Se carga solo el {@link Detector}, sin RabbitMQ ni servidor web, para que arranque más rápido.
 */
final class EjecucionLambda {

    /** Dirección de la Runtime API. Solo existe dentro de Lambda, por eso también sirve para saber dónde se ejecuta. */
    static final String VARIABLE_API = "AWS_LAMBDA_RUNTIME_API";

    private static final Logger LOG = LoggerFactory.getLogger(EjecucionLambda.class);

    private final HttpClient http = HttpClient.newHttpClient();
    private final String api;

    private EjecucionLambda(String servidor) {
        this.api = "http://" + servidor + "/2018-06-01/runtime/";
    }

    static void iniciar(String servidor) throws IOException, InterruptedException {
        EjecucionLambda lambda = new EjecucionLambda(servidor);
        Detector detector;
        ObjectMapper json;
        try {
            var contexto = new SpringApplicationBuilder(Contexto.class).web(WebApplicationType.NONE).run();
            detector = contexto.getBean(Detector.class);
            json = contexto.getBean(ObjectMapper.class);
        } catch (RuntimeException e) {
            lambda.enviar("init/error", error(new ObjectMapper(), e));
            throw e;
        }
        while (true) {
            lambda.atender(detector, json);
        }
    }

    /** Un evento: MovimientoNuevo en JSON; responde ResultadoDeteccion, igual que el disparador HTTP. */
    private void atender(Detector detector, ObjectMapper json) throws IOException, InterruptedException {
        // Sin límite de espera: Lambda puede congelar el proceso aquí hasta que llegue otro evento
        HttpResponse<byte[]> evento = http.send(HttpRequest.newBuilder(URI.create(api + "invocation/next")).build(),
                HttpResponse.BodyHandlers.ofByteArray());
        String invocacion = "invocation/" + evento.headers().firstValue("Lambda-Runtime-Aws-Request-Id").orElseThrow();
        try {
            ResultadoDeteccion resultado = ResultadoDeteccion.de(detector.evaluar(json.readValue(evento.body(), MovimientoNuevo.class)));
            enviar(invocacion + "/response", json.writeValueAsBytes(resultado));
        } catch (IOException | RuntimeException e) {
            LOG.warn("Evento rechazado: {}", e.getMessage());
            enviar(invocacion + "/error", error(json, e));
        }
    }

    private void enviar(String ruta, byte[] cuerpo) throws IOException, InterruptedException {
        http.send(HttpRequest.newBuilder(URI.create(api + ruta)).header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofByteArray(cuerpo)).build(), HttpResponse.BodyHandlers.discarding());
    }

    private static byte[] error(ObjectMapper json, Exception e) throws IOException {
        return json.writeValueAsBytes(Map.of("errorType", e.getClass().getSimpleName(), "errorMessage", String.valueOf(e.getMessage())));
    }

    /** Sin @Configuration a propósito: así no la recoge DetectorAplicacion cuando la función corre en Docker. */
    @Import(Detector.class)
    @EnableConfigurationProperties(PropiedadesDetector.class)
    @ImportAutoConfiguration(JacksonAutoConfiguration.class)
    static class Contexto {

        @Bean
        Clock reloj() {
            return Clock.systemUTC();
        }
    }
}
