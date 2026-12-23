package ec.udla.fintech.gateway;

import ec.udla.fintech.gateway.soporte.PruebaGatewayBase;
import ec.udla.fintech.gateway.soporte.Tokens;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.UUID;

import static com.github.tomakehurst.wiremock.client.WireMock.any;
import static com.github.tomakehurst.wiremock.client.WireMock.anyRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.anyUrl;
import static com.github.tomakehurst.wiremock.client.WireMock.jsonResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.http.Fault.CONNECTION_RESET_BY_PEER;
import static org.assertj.core.api.Assertions.assertThat;

class ResilienciaTest extends PruebaGatewayBase {

    @Test
    void siUnServicioCaeSeAbreSuCircuitoYLosDemasSiguen() throws InterruptedException {
        ALERTAS.stubFor(any(anyUrl()).willReturn(com.github.tomakehurst.wiremock.client.WireMock.aResponse()
                .withFault(CONNECTION_RESET_BY_PEER)));
        String token = Tokens.cliente(titular);
        for (int i = 0; i < 25; i++) {
            consultar("/v1/alertas", token).exchange().expectStatus().isEqualTo(503)
                    .expectHeader().valueEquals("Retry-After", "10")
                    .expectBody().jsonPath("$.codigo").isEqualTo("SERVICIO_NO_DISPONIBLE")
                    .jsonPath("$.ruta").isEqualTo("/v1/alertas");
        }
        int llamadas = ALERTAS.findAll(anyRequestedFor(anyUrl())).size();
        consultar("/v1/alertas", token).exchange().expectStatus().isEqualTo(503);
        assertThat(ALERTAS.findAll(anyRequestedFor(anyUrl()))).as("con el circuito abierto no se llama al servicio")
                .hasSize(llamadas);
        consultar("/v1/cuentas", token).exchange().expectStatus().isOk();

        ALERTAS.stubFor(any(anyUrl()).willReturn(okJson("{\"servicio\":\"alertas\"}")));
        Thread.sleep(2300);   // espera del circuito abierto en las pruebas
        consultar("/v1/alertas", token).exchange().expectStatus().isOk();
    }

    @Test
    void unServicioLentoNoDejaEsperandoAlUsuario() {
        RECOMENDACIONES.stubFor(any(anyUrl()).willReturn(okJson("{}").withFixedDelay(6000)));
        long inicio = System.nanoTime();
        consultar("/v1/tablero/gastos", Tokens.cliente(titular)).exchange().expectStatus().isEqualTo(503);
        assertThat(Duration.ofNanos(System.nanoTime() - inicio)).isLessThan(Duration.ofSeconds(4));
    }

    @Test
    void losErroresDelServicioLleganSinCambios() {
        CUENTAS.stubFor(any(anyUrl()).willReturn(jsonResponse("{\"codigo\":\"SIN_CONSENTIMIENTO\"}", 422)));
        consultar("/v1/cuentas/" + UUID.randomUUID(), Tokens.cliente(titular)).exchange().expectStatus().isEqualTo(422)
                .expectBody().jsonPath("$.codigo").isEqualTo("SIN_CONSENTIMIENTO");
    }
}
