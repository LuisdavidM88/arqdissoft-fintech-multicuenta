package ec.udla.fintech.notificador;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.core.WireMockConfiguration;
import com.icegreen.greenmail.configuration.GreenMailConfiguration;
import com.icegreen.greenmail.junit5.GreenMailExtension;
import com.icegreen.greenmail.util.ServerSetupTest;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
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

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.matchingJsonPath;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathMatching;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * La función con RabbitMQ real (Testcontainers), el servicio de push y el de consentimiento simulados con WireMock
 * y un servidor SMTP de prueba (GreenMail).
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class NotificadorIntegracionTest {

    static final RabbitMQContainer RABBITMQ = new RabbitMQContainer("rabbitmq:4.1-management-alpine");
    static final WireMockServer EXTERNOS = new WireMockServer(WireMockConfiguration.options().dynamicPort());
    static final String COLA = "notificador.alerta-creada";
    static final String RUTA_PUSH = "/--/api/v2/push/send";
    static String host;
    static int puerto;
    static String clave;

    @RegisterExtension
    static final GreenMailExtension SMTP = new GreenMailExtension(ServerSetupTest.SMTP)
            .withConfiguration(GreenMailConfiguration.aConfig().withDisabledAuthentication());

    static {
        RABBITMQ.start();
        EXTERNOS.start();
        host = RABBITMQ.getHost();
        puerto = RABBITMQ.getAmqpPort();
        clave = RABBITMQ.getAdminPassword();
        CachingConnectionFactory conexiones = new CachingConnectionFactory(host, puerto);
        conexiones.setUsername("guest");
        conexiones.setPassword(clave);
        RabbitAdmin admin = new RabbitAdmin(conexiones);
        TopicExchange alertas = new TopicExchange("fm.alertas", true, false);
        TopicExchange dlx = new TopicExchange("fm.dlx", true, false);
        Queue entrada = QueueBuilder.durable(COLA).quorum().deliveryLimit(5).deadLetterExchange("fm.dlx")
                .deadLetterRoutingKey(COLA).build();
        Queue fallidos = QueueBuilder.durable(COLA + ".dlq").build();
        admin.declareExchange(alertas);
        admin.declareExchange(dlx);
        admin.declareQueue(entrada);
        admin.declareQueue(fallidos);
        admin.declareBinding(BindingBuilder.bind(entrada).to(alertas).with("alerta.creada"));
        admin.declareBinding(BindingBuilder.bind(fallidos).to(dlx).with(COLA));
        conexiones.destroy();
    }

    @DynamicPropertySource
    static void propiedades(DynamicPropertyRegistry registro) {
        registro.add("spring.rabbitmq.host", () -> host);
        registro.add("spring.rabbitmq.port", () -> puerto);
        registro.add("spring.rabbitmq.username", () -> "guest");
        registro.add("spring.rabbitmq.password", () -> clave);
        registro.add("spring.mail.port", () -> ServerSetupTest.SMTP.getPort());
        registro.add("notificador.push.url", () -> EXTERNOS.baseUrl() + RUTA_PUSH);
        registro.add("notificador.consentimiento.url", EXTERNOS::baseUrl);
        registro.add("spring.cloud.stream.bindings.notificarAlerta-in-0.consumer.back-off-initial-interval", () -> "100");
    }

    @Autowired
    private Notificador notificador;

    @Autowired
    private RabbitTemplate rabbit;

    @Autowired
    private TestRestTemplate http;

    @BeforeEach
    void reiniciar() {
        EXTERNOS.resetAll();
        EXTERNOS.stubFor(post(urlEqualTo(RUTA_PUSH)).willReturn(okJson("{\"data\":[{\"status\":\"ok\",\"id\":\"x\"}]}")));
    }

    private void conCorreo(UUID titular) {
        EXTERNOS.stubFor(com.github.tomakehurst.wiremock.client.WireMock.get(
                        urlEqualTo("/internal/v1/titulares/" + titular + "/contacto"))
                .willReturn(okJson("{\"titularId\":\"" + titular + "\",\"nombre\":\"Ana\",\"correo\":\"ana@ejemplo.ec\"}")));
    }

    static AlertaCreada alerta(UUID titular, List<String> canales) {
        return new AlertaCreada(UUID.randomUUID(), "AlertaCreada", 1, Instant.now(), UUID.randomUUID(), titular, "BANCO_A",
                "El monto supera 65 veces tu promedio de 30 días (28,16 USD)", new BigDecimal("1850.00"), "USD",
                "Tecno Import", Instant.parse("2026-12-14T07:17:00Z"), canales,
                List.of(new AlertaCreada.DispositivoDestino("android", "ExponentPushToken[abc]")));
    }

    static String json(UUID titular, String canales) {
        return """
                {"idEvento":"%s","tipoEvento":"AlertaCreada","version":1,"ocurridoEn":"%s","alertaId":"%s",
                 "titularId":"%s","bancoId":"BANCO_A","motivo":"Movimiento en horario nocturno (02:17)",
                 "monto":1850.00,"moneda":"USD","comercio":"Tecno Import","fechaMovimiento":"2026-12-14T07:17:00Z",
                 "canales":%s,"dispositivos":[{"plataforma":"ios","tokenPush":"ExponentPushToken[ios-1]"}]}
                """.formatted(UUID.randomUUID(), Instant.now(), UUID.randomUUID(), titular, canales);
    }

    private void publicar(String cuerpo) {
        MessageProperties p = new MessageProperties();
        p.setContentType(MessageProperties.CONTENT_TYPE_JSON);
        rabbit.send("fm.alertas", "alerta.creada", new Message(cuerpo.getBytes(StandardCharsets.UTF_8), p));
    }

    @Test
    void unaAlertaCreadaEnRabbitLlegaPorPushYPorCorreo() throws Exception {
        UUID titular = UUID.randomUUID();
        conCorreo(titular);

        publicar(json(titular, "[\"push\",\"correo\"]"));

        assertThat(SMTP.waitForIncomingEmail(10000, 1)).isTrue();
        MimeMessage recibido = SMTP.getReceivedMessages()[0];
        assertThat(recibido.getAllRecipients()[0].toString()).isEqualTo("ana@ejemplo.ec");
        assertThat(recibido.getSubject()).isEqualTo("Alerta: movimiento inusual en tu cuenta (1.850,00 USD)");
        String texto = (String) recibido.getContent();
        assertThat(texto).contains("Hola, Ana").contains("Tecno Import").contains("14/12/2026 02:17")
                .contains("Movimiento en horario nocturno (02:17)");
        EXTERNOS.verify(postRequestedFor(urlEqualTo(RUTA_PUSH))
                .withRequestBody(matchingJsonPath("$[0].to", equalTo("ExponentPushToken[ios-1]")))
                .withRequestBody(matchingJsonPath("$[0].title", equalTo("Movimiento inusual en tu cuenta"))));
        EXTERNOS.verify(getRequestedFor(urlPathMatching("/internal/v1/titulares/.*/contacto"))
                .withHeader("X-Servicio", equalTo("fn-notificador")));
    }

    @Test
    void soloUsaLosCanalesQueEligioElUsuario() {
        Notificador.Resultado r = notificador.notificar(alerta(UUID.randomUUID(), List.of("push")));

        assertThat(r.enviados()).containsExactly("push");
        EXTERNOS.verify(0, getRequestedFor(urlPathMatching("/internal/.*")));
        assertThat(SMTP.getReceivedMessages()).isEmpty();
    }

    @Test
    void sinCorreoRegistradoEntregaSoloElPush() {
        Notificador.Resultado r = notificador.notificar(alerta(UUID.randomUUID(), List.of("push", "correo")));

        assertThat(r.enviados()).containsExactly("push");
        assertThat(r.sinDestino()).containsExactly("correo");
    }

    @Test
    void siFallaElPushIgualLlegaElCorreo() {
        UUID titular = UUID.randomUUID();
        conCorreo(titular);
        EXTERNOS.stubFor(post(urlEqualTo(RUTA_PUSH)).willReturn(aResponse().withStatus(503)));

        Notificador.Resultado r = notificador.notificar(alerta(titular, List.of("push", "correo")));

        assertThat(r.enviados()).containsExactly("correo");
        assertThat(r.fallidos()).isEqualTo(1);
        assertThat(SMTP.getReceivedMessages()).hasSize(1);
    }

    @Test
    void siFallanTodosLosCanalesLaAlertaTerminaEnLaColaDeFallidos() {
        EXTERNOS.stubFor(post(urlEqualTo(RUTA_PUSH)).willReturn(aResponse().withStatus(503)));
        assertThatThrownBy(() -> notificador.notificar(alerta(UUID.randomUUID(), List.of("push"))))
                .isInstanceOf(IllegalStateException.class);

        publicar(json(UUID.randomUUID(), "[\"push\"]"));

        assertThat(rabbit.receive(COLA + ".dlq", 15000)).isNotNull();
    }

    @Test
    void laMismaFuncionSeInvocaPorHttp() {
        HttpHeaders cabeceras = new HttpHeaders();
        cabeceras.setContentType(MediaType.APPLICATION_JSON);

        ResponseEntity<String> respuesta = http.postForEntity("/notificarAlerta",
                new HttpEntity<>(json(UUID.randomUUID(), "[\"push\"]"), cabeceras), String.class);

        assertThat(respuesta.getStatusCode().is2xxSuccessful()).isTrue();
        EXTERNOS.verify(1, postRequestedFor(urlEqualTo(RUTA_PUSH)));
    }
}
