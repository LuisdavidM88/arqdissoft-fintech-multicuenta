package ec.udla.fintech.gateway;

import ec.udla.fintech.gateway.soporte.PruebaGatewayBase;
import ec.udla.fintech.gateway.soporte.Tokens;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

import static com.github.tomakehurst.wiremock.client.WireMock.absent;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.matching;
import static com.github.tomakehurst.wiremock.client.WireMock.patchRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;

class EnrutamientoTest extends PruebaGatewayBase {

    @ParameterizedTest
    @CsvSource({
            "/v1/cuentas, cuentas", "/v1/cuentas/7/movimientos, cuentas", "/v1/movimientos?banco=BANCO_A, cuentas",
            "/v1/sincronizaciones/7, cuentas", "/v1/consentimientos, consentimiento", "/v1/titular/datos, consentimiento",
            "/v1/titular/auditoria, consentimiento", "/v1/alertas, alertas", "/v1/reglas, alertas",
            "/v1/tablero/recomendaciones, recomendaciones", "/v1/tablero/gastos?mes=2026-12, recomendaciones"})
    void cadaRutaDelContratoLlegaASuServicio(String ruta, String servicio) {
        consultar(ruta, Tokens.cliente(titular)).exchange().expectStatus().isOk()
                .expectBody().jsonPath("$.servicio").isEqualTo(servicio);
    }

    @Test
    void laIdentidadSaleDelTokenYNoDeLoQueEnvieElCliente() {
        consultar("/v1/cuentas", Tokens.cliente(titular))
                .header("X-Titular-Id", "11111111-1111-1111-1111-111111111111")
                .header("X-Rol", "soporte")
                .exchange().expectStatus().isOk()
                .expectHeader().valueMatches("X-Request-Id", "[0-9a-f-]{36}");
        CUENTAS.verify(getRequestedFor(urlEqualTo("/v1/cuentas"))
                .withHeader("X-Titular-Id", equalTo(titular))
                .withHeader("X-Rol", equalTo("cliente"))
                .withHeader("X-Request-Id", matching("[0-9a-f-]{36}"))
                .withHeader(HttpHeaders.AUTHORIZATION, absent()));
    }

    @Test
    void elRolDeSoporteLlegaAlServicioDeConsentimiento() {
        web.patch().uri("/v1/titular/solicitudes/7").header(HttpHeaders.AUTHORIZATION, "Bearer " + Tokens.soporte(titular))
                .contentType(MediaType.APPLICATION_JSON).bodyValue("{\"estado\":\"ATENDIDA\"}")
                .exchange().expectStatus().isOk();
        CONSENTIMIENTO.verify(patchRequestedFor(urlEqualTo("/v1/titular/solicitudes/7"))
                .withHeader("X-Rol", equalTo("soporte")).withHeader("X-Titular-Id", equalTo(titular)));
    }

    @Test
    void reenviaElCuerpoLaClaveDeIdempotenciaYElIdDePeticion() {
        web.post().uri("/v1/consentimientos").header(HttpHeaders.AUTHORIZATION, "Bearer " + Tokens.cliente(titular))
                .header("Idempotency-Key", "0b9f7f0e-6c0c-4c39-9f3e-3a1f2c4d5e6f").header("X-Request-Id", "web-12345678")
                .contentType(MediaType.APPLICATION_JSON).bodyValue("{\"bancoId\":\"BANCO_A\"}")
                .exchange().expectStatus().isOk().expectHeader().valueEquals("X-Request-Id", "web-12345678");
        CONSENTIMIENTO.verify(postRequestedFor(urlEqualTo("/v1/consentimientos"))
                .withHeader("Idempotency-Key", equalTo("0b9f7f0e-6c0c-4c39-9f3e-3a1f2c4d5e6f"))
                .withHeader("X-Request-Id", equalTo("web-12345678"))
                .withRequestBody(equalToJson("{\"bancoId\":\"BANCO_A\"}")));
    }

    @Test
    void unaRutaQueNoExisteResponde404ConElEsquemaDelContrato() {
        consultar("/v1/inversiones", Tokens.cliente(titular)).exchange().expectStatus().isNotFound()
                .expectBody().jsonPath("$.codigo").isEqualTo("NO_EXISTE").jsonPath("$.ruta").isEqualTo("/v1/inversiones");
    }
}
