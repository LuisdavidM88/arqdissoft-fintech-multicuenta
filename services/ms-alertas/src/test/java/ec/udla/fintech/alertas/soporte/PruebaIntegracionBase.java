package ec.udla.fintech.alertas.soporte;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import ec.udla.fintech.alertas.eventos.ConfiguracionMensajeria;
import ec.udla.fintech.alertas.persistencia.ConsentimientoLocalRepositorio;
import ec.udla.fintech.alertas.persistencia.EventoSalienteRepositorio;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.amqp.core.AmqpAdmin;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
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
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Base de las pruebas de integración: PostgreSQL 17 y RabbitMQ 4.1 reales con Testcontainers. */
@SpringBootTest
@AutoConfigureMockMvc
public abstract class PruebaIntegracionBase {

    /** Cola de la prueba que recibe los AlertaCreada que publica el servicio. */
    protected static final String COLA_ALERTAS = "prueba.alerta-creada";

    protected static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17-alpine");
    protected static final RabbitMQContainer RABBITMQ = new RabbitMQContainer("rabbitmq:4.1-management-alpine");

    static {
        Startables.deepStart(POSTGRES, RABBITMQ).join();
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
        registro.add("alertas.eventos.relevo-ms", () -> "200");
        registro.add("alertas.eventos.espera-confirmacion-ms", () -> "2000");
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

    @Autowired
    protected ConsentimientoLocalRepositorio consentimientos;

    @BeforeEach
    void prepararCola() {
        TopicExchange exchange = new TopicExchange(ConfiguracionMensajeria.EXCHANGE_ALERTAS, true, false);
        Queue cola = new Queue(COLA_ALERTAS, false);
        admin.declareQueue(cola);
        admin.declareBinding(BindingBuilder.bind(cola).to(exchange).with("alerta.creada"));
        Esperar.hasta(Duration.ofSeconds(10), () -> eventosSalientes.countByPublicadoEnIsNull() == 0);
        admin.purgeQueue(COLA_ALERTAS, false);
    }

    /** Evento como lo publica la función detectora. */
    protected static String movimientoInusual(UUID idEvento, UUID titular, String banco, String fecha, String monto,
                                              String comercio, String senales) {
        return """
                {"idEvento":"%s","tipoEvento":"MovimientoInusual","version":1,"ocurridoEn":"%s",
                 "idEventoOrigen":"%s","titularId":"%s","cuentaId":"%s","bancoId":"%s","movimientoId":"%s",
                 "fecha":"%s","monto":%s,"moneda":"USD","descripcion":"COMPRA","comercio":%s,
                 "senales":%s,"cantidadDebitos30Dias":7,"promedioDebito30Dias":28.16,"vecesPromedio":65.69}
                """.formatted(idEvento, Instant.now(), UUID.randomUUID(), titular, UUID.randomUUID(), banco,
                UUID.randomUUID(), fecha, monto, comercio == null ? "null" : "\"" + comercio + "\"", senales);
    }

    /** Consentimiento DETECTAR_MOVIMIENTOS_INUSUALES como lo publica el servicio de consentimiento; espera a aplicarlo. */
    protected UUID autorizar(UUID titular, String banco) {
        UUID consentimiento = UUID.randomUUID();
        consentimiento("ConsentimientoOtorgado", consentimiento, titular, banco, "DETECTAR_MOVIMIENTOS_INUSUALES");
        Esperar.hasta(Duration.ofSeconds(10), () -> consentimientos.estado(consentimiento).isPresent());
        return consentimiento;
    }

    protected void consentimiento(String tipoEvento, UUID consentimientoId, UUID titular, String banco,
                                  String finalidad) {
        String clave = "ConsentimientoOtorgado".equals(tipoEvento) ? "consentimiento.otorgado" : "consentimiento.revocado";
        String cuerpo = """
                {"idEvento":"%s","tipoEvento":"%s","version":1,"ocurridoEn":"%s","consentimientoId":"%s",
                 "titularId":"%s","bancoId":"%s","finalidad":"%s","alcance":["MOVIMIENTOS"],
                 "estado":"VIGENTE","vigenteHasta":"2099-12-31","motivo":null}
                """.formatted(UUID.randomUUID(), tipoEvento, Instant.now(), consentimientoId, titular, banco, finalidad);
        MessageProperties propiedades = new MessageProperties();
        propiedades.setContentType(MessageProperties.CONTENT_TYPE_JSON);
        rabbit.send(ConfiguracionMensajeria.EXCHANGE_CONSENTIMIENTOS, clave,
                new Message(cuerpo.getBytes(StandardCharsets.UTF_8), propiedades));
    }

    protected void publicarMovimientoInusual(String cuerpo) {
        MessageProperties propiedades = new MessageProperties();
        propiedades.setContentType(MessageProperties.CONTENT_TYPE_JSON);
        rabbit.send(ConfiguracionMensajeria.EXCHANGE_ALERTAS, "movimiento.inusual",
                new Message(cuerpo.getBytes(StandardCharsets.UTF_8), propiedades));
    }

    protected List<Message> recibirAlertasCreadas(long esperaMs) {
        List<Message> mensajes = new ArrayList<>();
        Message m;
        while ((m = rabbit.receive(COLA_ALERTAS, esperaMs)) != null) {
            mensajes.add(m);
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

    protected static BigDecimal usd(String monto) {
        return new BigDecimal(monto);
    }
}
