package ec.udla.fintech.consentimiento.soporte;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.client.WireMock;
import com.github.tomakehurst.wiremock.core.WireMockConfiguration;
import ec.udla.fintech.consentimiento.eventos.ConfiguracionMensajeria;
import ec.udla.fintech.consentimiento.persistencia.EventoSalienteRepositorio;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.amqp.core.AmqpAdmin;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.containers.RabbitMQContainer;
import org.testcontainers.lifecycle.Startables;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * Base de las pruebas de integración: PostgreSQL 17 y RabbitMQ 4.1 reales (Testcontainers) y un servicio de
 * cuentas simulado con WireMock. Los contenedores se inician una sola vez y todas las clases comparten el contexto.
 */
@SpringBootTest
@AutoConfigureMockMvc
public abstract class PruebaIntegracionBase {

    /** Cola de la prueba que recibe todos los eventos consentimiento.* que publica el servicio. */
    protected static final String COLA_EVENTOS = "prueba.eventos-consentimiento";

    protected static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17-alpine");
    protected static final RabbitMQContainer RABBITMQ = new RabbitMQContainer("rabbitmq:4.1-management-alpine");
    protected static final WireMockServer SERVICIO_CUENTAS =
            new WireMockServer(WireMockConfiguration.options().dynamicPort());

    /** Keycloak simulado: token del servicio y borrado de usuarios. */
    protected static final WireMockServer IDENTIDAD =
            new WireMockServer(WireMockConfiguration.options().dynamicPort());

    static {
        Startables.deepStart(POSTGRES, RABBITMQ).join();
        SERVICIO_CUENTAS.start();
        IDENTIDAD.start();
    }

    @DynamicPropertySource
    static void propiedades(DynamicPropertyRegistry registro) {
        registro.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registro.add("spring.datasource.username", POSTGRES::getUsername);
        registro.add("spring.datasource.password", POSTGRES::getPassword);
        registro.add("spring.rabbitmq.host", RABBITMQ::getHost);
        registro.add("spring.rabbitmq.port", RABBITMQ::getAmqpPort);
        registro.add("spring.rabbitmq.username", () -> "guest");
        registro.add("spring.rabbitmq.password", RABBITMQ::getAdminPassword);
        registro.add("spring.rabbitmq.listener.simple.retry.initial-interval", () -> "100ms");
        registro.add("servicios.cuentas.url", SERVICIO_CUENTAS::baseUrl);
        registro.add("servicios.cuentas.tiempo-lectura", () -> "1s");
        registro.add("servicios.identidad.url", IDENTIDAD::baseUrl);
        registro.add("servicios.identidad.secreto", () -> "secreto-de-prueba");
        registro.add("consentimiento.borrado-acceso.cada", () -> "300ms");
        registro.add("consentimiento.eventos.relevo-ms", () -> "200");
        registro.add("consentimiento.eventos.espera-confirmacion-ms", () -> "2000");
    }

    @Autowired
    protected MockMvc mvc;

    @Autowired
    protected RabbitTemplate rabbit;

    @Autowired
    protected AmqpAdmin admin;

    @Autowired
    protected ObjectMapper json;

    @Autowired
    private EventoSalienteRepositorio eventosSalientes;

    @BeforeEach
    void prepararColaYServicioCuentas() {
        TopicExchange exchange = new TopicExchange(ConfiguracionMensajeria.EXCHANGE_CONSENTIMIENTOS, true, false);
        Queue cola = new Queue(COLA_EVENTOS, false);
        admin.declareExchange(exchange);
        admin.declareQueue(cola);
        admin.declareBinding(BindingBuilder.bind(cola).to(exchange).with("consentimiento.#"));
        // Los eventos de la prueba anterior terminan de salir antes de vaciar la cola
        Esperar.hasta(Duration.ofSeconds(10), () -> eventosSalientes.countByPublicadoEnIsNull() == 0);
        admin.purgeQueue(COLA_EVENTOS, false);
        SERVICIO_CUENTAS.resetAll();
        IDENTIDAD.resetAll();
        IDENTIDAD.stubFor(WireMock.post("/auth/realms/fintech/protocol/openid-connect/token")
                .withRequestBody(WireMock.containing("client_id=ms-consentimiento"))
                .withRequestBody(WireMock.containing("client_secret=secreto-de-prueba"))
                .willReturn(WireMock.okJson("{\"access_token\":\"token-del-servicio\"}")));
        IDENTIDAD.stubFor(WireMock.delete(WireMock.urlPathMatching("/auth/admin/realms/fintech/users/.+"))
                .willReturn(WireMock.noContent()));
    }

    /** Lee todos los eventos que lleguen a la cola de la prueba hasta que pase la espera sin mensajes. */
    protected List<Message> recibirEventos(long esperaMs) {
        List<Message> mensajes = new ArrayList<>();
        Message mensaje;
        while ((mensaje = rabbit.receive(COLA_EVENTOS, esperaMs)) != null) {
            mensajes.add(mensaje);
        }
        return mensajes;
    }

    protected JsonNode cuerpo(Message mensaje) {
        try {
            return json.readTree(mensaje.getBody());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
