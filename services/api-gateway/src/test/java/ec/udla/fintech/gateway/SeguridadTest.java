package ec.udla.fintech.gateway;

import ec.udla.fintech.gateway.soporte.PruebaGatewayBase;
import ec.udla.fintech.gateway.soporte.Tokens;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpHeaders;

import java.time.Instant;
import java.util.Date;
import java.util.List;

import static com.github.tomakehurst.wiremock.client.WireMock.anyUrl;
import static com.github.tomakehurst.wiremock.client.WireMock.anyRequestedFor;

class SeguridadTest extends PruebaGatewayBase {

    @Test
    void sinTokenResponde401ConElEsquemaDelContrato() {
        web.get().uri("/v1/cuentas").exchange()
                .expectStatus().isUnauthorized()
                .expectHeader().valueEquals(HttpHeaders.WWW_AUTHENTICATE, "Bearer")
                .expectBody()
                .jsonPath("$.codigo").isEqualTo("NO_AUTENTICADO")
                .jsonPath("$.status").isEqualTo(401)
                .jsonPath("$.ruta").isEqualTo("/v1/cuentas")
                .jsonPath("$.fecha").isNotEmpty();
        CUENTAS.verify(0, anyRequestedFor(anyUrl()));
    }

    @Test
    void rechazaTokensVencidosAjenosODeOtraAudiencia() {
        rechazado(Tokens.clienteCon(titular, c -> c.expirationTime(Date.from(Instant.now().minusSeconds(120)))));
        rechazado(Tokens.clienteCon(titular, c -> c.audience("account")));
        rechazado(Tokens.clienteCon(titular, c -> c.issuer("http://localhost:8080/auth/realms/master")));
        rechazado(Tokens.firmadoPorOtro(titular));
        rechazado("esto.no.es-un-token");
        CUENTAS.verify(0, anyRequestedFor(anyUrl()));
    }

    private void rechazado(String token) {
        consultar("/v1/cuentas", token).exchange().expectStatus().isUnauthorized()
                .expectBody().jsonPath("$.codigo").isEqualTo("NO_AUTENTICADO");
    }

    @ParameterizedTest
    @ValueSource(strings = {"/v1/cuentas", "/v1/movimientos", "/v1/consentimientos", "/v1/alertas", "/v1/reglas",
            "/v1/tablero/gastos", "/v1/titular/datos"})
    void soporteNoVeLosDatosFinancierosDeLosClientes(String ruta) {
        consultar(ruta, Tokens.soporte(titular)).exchange().expectStatus().isForbidden()
                .expectBody().jsonPath("$.codigo").isEqualTo("SIN_PERMISO");
    }

    @Test
    void soporteAtiendeSolicitudesYRevisaLaAuditoria() {
        consultar("/v1/titular/solicitudes", Tokens.soporte(titular)).exchange().expectStatus().isOk();
        consultar("/v1/titular/auditoria?titularId=" + titular, Tokens.soporte(titular)).exchange().expectStatus().isOk();
    }

    @Test
    void cadaScopeAbreSoloSusRutas() {
        String soloTitular = Tokens.con(titular, List.of("cliente"), "openid titular");
        String soloCuentas = Tokens.con(titular, List.of("cliente"), "openid cuentas");
        consultar("/v1/cuentas", soloTitular).exchange().expectStatus().isForbidden();
        consultar("/v1/titular/datos", soloTitular).exchange().expectStatus().isOk();
        consultar("/v1/titular/datos", soloCuentas).exchange().expectStatus().isForbidden();
        consultar("/v1/cuentas", soloCuentas).exchange().expectStatus().isOk();
    }

    @ParameterizedTest
    @ValueSource(strings = {"/auth/admin/master/console/", "/auth/realms/master/protocol/openid-connect/token",
            "/internal/v1/titulares/1/contacto", "/actuator/health", "/respaldo/cuentas"})
    void loInternoNoEsAccesibleDesdeFuera(String ruta) {
        web.get().uri(ruta).exchange().expectStatus().isUnauthorized();
        consultar(ruta, Tokens.cliente(titular)).exchange()
                .expectStatus().value(estado -> org.assertj.core.api.Assertions.assertThat(estado).isIn(403, 404));
        IDENTIDAD.verify(0, anyRequestedFor(com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo(ruta)));
        CONSENTIMIENTO.verify(0, anyRequestedFor(anyUrl()));
    }

    @Test
    void elInicioDeSesionEsPublico() {
        web.get().uri("/auth/realms/fintech/.well-known/openid-configuration").exchange().expectStatus().isOk()
                .expectBody().jsonPath("$.servicio").isEqualTo("identidad");
    }

    @Test
    void soloLaWebAutorizadaPuedeLlamarDesdeElNavegador() {
        web.options().uri("/v1/cuentas").header(HttpHeaders.ORIGIN, "http://localhost:5173")
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST")
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "authorization,content-type,idempotency-key")
                .exchange().expectStatus().isOk()
                .expectHeader().valueEquals(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "http://localhost:5173");
        web.options().uri("/v1/cuentas").header(HttpHeaders.ORIGIN, "https://otro-sitio.com")
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST")
                .exchange().expectStatus().isForbidden();
    }
}
