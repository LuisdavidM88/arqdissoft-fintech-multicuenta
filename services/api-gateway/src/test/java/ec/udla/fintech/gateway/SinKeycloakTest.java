package ec.udla.fintech.gateway;

import ec.udla.fintech.gateway.soporte.PruebaGatewayBase;
import ec.udla.fintech.gateway.soporte.Tokens;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

/** Las claves públicas quedan en memoria; si nunca se pudieron pedir, el gateway lo dice con 503 y no con 401. */
@TestPropertySource(properties =
        "spring.security.oauth2.resourceserver.jwt.jwk-set-uri=http://localhost:1/auth/realms/fintech/protocol/openid-connect/certs")
class SinKeycloakTest extends PruebaGatewayBase {

    @Test
    void sinLasClavesDeKeycloakResponde503() {
        consultar("/v1/cuentas", Tokens.cliente(titular)).exchange().expectStatus().isEqualTo(503)
                .expectHeader().valueEquals("Retry-After", "10")
                .expectBody().jsonPath("$.codigo").isEqualTo("SERVICIO_NO_DISPONIBLE");
    }
}
