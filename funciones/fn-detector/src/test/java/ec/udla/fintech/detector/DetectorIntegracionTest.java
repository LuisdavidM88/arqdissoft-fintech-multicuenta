package ec.udla.fintech.detector;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.connection.CachingConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.RabbitMQContainer;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * La función conectada a un RabbitMQ real con la misma topología de infra/rabbitmq/definitions.json:
 * consume de detector.movimiento-nuevo y publica en fm.alertas.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class DetectorIntegracionTest {

    static final RabbitMQContainer RABBITMQ = new RabbitMQContainer("rabbitmq:4.1-management-alpine");
    static final String COLA_ENTRADA = "detector.movimiento-nuevo";
    static final String COLA_PRUEBA = "prueba.movimiento-inusual";
    static String host;
    static int puerto;
    static String usuario;
    static String clave;

    static {
        RABBITMQ.start();
        host = RABBITMQ.getHost();
        puerto = RABBITMQ.getAmqpPort();
        usuario = "guest";
        clave = RABBITMQ.getAdminPassword();
        declararTopologia();
    }

    /** Lo que en producción crea definitions.json al arrancar RabbitMQ. */
    static void declararTopologia() {
        CachingConnectionFactory conexiones = new CachingConnectionFactory(host, puerto);
        conexiones.setUsername(usuario);
        conexiones.setPassword(clave);
        RabbitAdmin admin = new RabbitAdmin(conexiones);
        TopicExchange movimientos = new TopicExchange("fm.movimientos", true, false);
        TopicExchange alertas = new TopicExchange("fm.alertas", true, false);
        TopicExchange dlx = new TopicExchange("fm.dlx", true, false);
        Queue entrada = QueueBuilder.durable(COLA_ENTRADA).quorum().deliveryLimit(5)
                .deadLetterExchange("fm.dlx").deadLetterRoutingKey(COLA_ENTRADA).build();
        Queue fallidos = QueueBuilder.durable(COLA_ENTRADA + ".dlq").build();
        Queue prueba = new Queue(COLA_PRUEBA, false);
        admin.declareExchange(movimientos);
        admin.declareExchange(alertas);
        admin.declareExchange(dlx);
        admin.declareQueue(entrada);
        admin.declareQueue(fallidos);
        admin.declareQueue(prueba);
        admin.declareBinding(BindingBuilder.bind(entrada).to(movimientos).with("movimiento.nuevo"));
        admin.declareBinding(BindingBuilder.bind(fallidos).to(dlx).with(COLA_ENTRADA));
        admin.declareBinding(BindingBuilder.bind(prueba).to(alertas).with("movimiento.inusual"));
        conexiones.destroy();
    }

    @DynamicPropertySource
    static void propiedades(DynamicPropertyRegistry registro) {
        registro.add("spring.rabbitmq.host", () -> host);
        registro.add("spring.rabbitmq.port", () -> puerto);
        registro.add("spring.rabbitmq.username", () -> usuario);
        registro.add("spring.rabbitmq.password", () -> clave);
        registro.add("spring.cloud.stream.bindings.detectarMovimientoInusual-in-0.consumer.back-off-initial-interval",
                () -> "100");
    }

    @Autowired
    private RabbitTemplate rabbit;

    @Autowired
    private TestRestTemplate http;

    @Autowired
    private ObjectMapper json;

    @BeforeEach
    void vaciar() {
        while (rabbit.receive(COLA_PRUEBA) != null) {
            // descarta lo que quedó de otra prueba
        }
    }

    static String evento(UUID idEvento, String tipo, String monto, String fecha) {
        return """
                {"idEvento":"%s","tipoEvento":"MovimientoNuevo","version":1,"ocurridoEn":"%s","titularId":"%s",
                 "cuentaId":"%s","bancoId":"BANCO_A","movimientoId":"%s","idExterno":"A-20261214-009","fecha":"%s",
                 "tipo":"%s","monto":%s,"moneda":"USD","descripcion":"TECNO IMPORT ONLINE","comercio":"Tecno Import",
                 "contexto":{"cantidadDebitos30Dias":7,"promedioDebito30Dias":28.16}}
                """.formatted(idEvento, Instant.now(), UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), fecha,
                tipo, monto);
    }

    private void publicar(String cuerpo) {
        MessageProperties propiedades = new MessageProperties();
        propiedades.setContentType(MessageProperties.CONTENT_TYPE_JSON);
        rabbit.send("fm.movimientos", "movimiento.nuevo", new Message(cuerpo.getBytes(StandardCharsets.UTF_8), propiedades));
    }

    @Test
    void consumeMovimientoNuevoYPublicaMovimientoInusualEnFmAlertas() throws Exception {
        UUID idEvento = UUID.randomUUID();
        publicar(evento(UUID.randomUUID(), "DEBITO", "35.50", "2026-12-14T20:30:00Z"));
        publicar(evento(idEvento, "DEBITO", "1850.00", "2026-12-14T07:17:00Z"));

        Message salida = rabbit.receive(COLA_PRUEBA, 10000);

        assertThat(salida).isNotNull();
        JsonNode inusual = json.readTree(salida.getBody());
        assertThat(inusual.get("tipoEvento").asText()).isEqualTo("MovimientoInusual");
        assertThat(inusual.get("idEventoOrigen").asText()).isEqualTo(idEvento.toString());
        assertThat(inusual.get("senales").toString()).isEqualTo("[\"MONTO_ATIPICO\",\"HORARIO_NOCTURNO\",\"MONTO_ELEVADO\"]");
        assertThat(salida.getMessageProperties().getReceivedRoutingKey()).isEqualTo("movimiento.inusual");
        assertThat(rabbit.receive(COLA_PRUEBA, 1500)).isNull();
    }

    @Test
    void unEventoIncompletoTerminaEnLaColaDeFallidos() {
        publicar("{\"tipoEvento\":\"MovimientoNuevo\",\"tipo\":\"DEBITO\"}");

        assertThat(rabbit.receive(COLA_ENTRADA + ".dlq", 15000)).isNotNull();
        assertThat(rabbit.receive(COLA_PRUEBA, 500)).isNull();
    }

    @Test
    void laMismaLogicaSeInvocaPorHttp() {
        HttpHeaders cabeceras = new HttpHeaders();
        cabeceras.setContentType(MediaType.APPLICATION_JSON);

        ResponseEntity<String> inusual = http.postForEntity("/evaluarMovimiento",
                new HttpEntity<>(evento(UUID.randomUUID(), "DEBITO", "1850.00", "2026-12-14T07:17:00Z"), cabeceras),
                String.class);
        ResponseEntity<String> normal = http.postForEntity("/evaluarMovimiento",
                new HttpEntity<>(evento(UUID.randomUUID(), "DEBITO", "35.50", "2026-12-14T20:30:00Z"), cabeceras),
                String.class);

        assertThat(inusual.getStatusCode().is2xxSuccessful()).isTrue();
        assertThat(inusual.getBody()).contains("\"inusual\":true")
                .contains("\"senales\":[\"MONTO_ATIPICO\",\"HORARIO_NOCTURNO\",\"MONTO_ELEVADO\"]");
        assertThat(normal.getStatusCode().is2xxSuccessful()).isTrue();
        assertThat(normal.getBody()).contains("\"inusual\":false");
        // Invocarla por HTTP no publica nada en RabbitMQ
        assertThat(rabbit.receive(COLA_PRUEBA, 1000)).isNull();
    }
}
