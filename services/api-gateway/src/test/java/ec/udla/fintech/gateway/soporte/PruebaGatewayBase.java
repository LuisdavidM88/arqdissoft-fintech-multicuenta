package ec.udla.fintech.gateway.soporte;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.core.WireMockConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.testcontainers.containers.GenericContainer;

import java.util.UUID;

import static com.github.tomakehurst.wiremock.client.WireMock.any;
import static com.github.tomakehurst.wiremock.client.WireMock.anyUrl;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;

/** Gateway completo con Redis 7.4 real; los microservicios y Keycloak se simulan con WireMock, uno por servicio. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
public abstract class PruebaGatewayBase {

    protected static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7.4-alpine").withExposedPorts(6379);
    protected static final WireMockServer CUENTAS = servidor();
    protected static final WireMockServer CONSENTIMIENTO = servidor();
    protected static final WireMockServer ALERTAS = servidor();
    protected static final WireMockServer RECOMENDACIONES = servidor();
    protected static final WireMockServer IDENTIDAD = servidor();

    static {
        REDIS.start();
    }

    @DynamicPropertySource
    static void propiedades(DynamicPropertyRegistry registro) {
        registro.add("spring.data.redis.host", REDIS::getHost);
        registro.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
        registro.add("spring.data.redis.password", () -> "");
        registro.add("CUENTAS_URL", CUENTAS::baseUrl);
        registro.add("CONSENTIMIENTO_URL", CONSENTIMIENTO::baseUrl);
        registro.add("ALERTAS_URL", ALERTAS::baseUrl);
        registro.add("RECOMENDACIONES_URL", RECOMENDACIONES::baseUrl);
        registro.add("IDENTIDAD_URL", IDENTIDAD::baseUrl);
        registro.add("management.server.port", () -> "0");
        registro.add("gateway.circuito.tiempo-maximo", () -> "2s");
        registro.add("gateway.circuito.espera-abierto", () -> "2s");
    }

    @Autowired
    protected WebTestClient web;

    protected String titular;

    @BeforeEach
    void preparar() {
        titular = UUID.randomUUID().toString();
        responder(CUENTAS, "cuentas");
        responder(CONSENTIMIENTO, "consentimiento");
        responder(ALERTAS, "alertas");
        responder(RECOMENDACIONES, "recomendaciones");
        responder(IDENTIDAD, "identidad");
        IDENTIDAD.stubFor(get("/auth/realms/fintech/protocol/openid-connect/certs").willReturn(okJson(Tokens.jwks())));
    }

    protected WebTestClient.RequestHeadersSpec<?> consultar(String ruta, String token) {
        return web.get().uri(ruta).header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
    }

    private static void responder(WireMockServer servidor, String nombre) {
        servidor.resetAll();
        servidor.stubFor(any(anyUrl()).willReturn(okJson("{\"servicio\":\"" + nombre + "\"}")));
    }

    private static WireMockServer servidor() {
        WireMockServer servidor = new WireMockServer(WireMockConfiguration.options().dynamicPort());
        servidor.start();
        return servidor;
    }
}
