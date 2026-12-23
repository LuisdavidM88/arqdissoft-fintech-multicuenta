package ec.udla.fintech.gateway;

import ec.udla.fintech.gateway.soporte.PruebaGatewayBase;
import ec.udla.fintech.gateway.soporte.Tokens;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.TestPropertySource;

/** Si Redis no responde, la plataforma sigue atendiendo aunque por un momento no haya límite de peticiones. */
@TestPropertySource(properties = {"spring.data.redis.url=redis://localhost:1", "spring.data.redis.timeout=300ms"})
class SinRedisTest extends PruebaGatewayBase {

    @Test
    void sigueAtendiendoSinRedis() {
        for (int i = 0; i < 8; i++) {
            web.post().uri("/v1/sincronizaciones").header(HttpHeaders.AUTHORIZATION, "Bearer " + Tokens.cliente(titular))
                    .exchange().expectStatus().isOk().expectHeader().doesNotExist("X-RateLimit-Remaining");
        }
    }
}
