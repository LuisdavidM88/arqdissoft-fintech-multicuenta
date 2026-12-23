package ec.udla.fintech.gateway;

import ec.udla.fintech.gateway.soporte.PruebaGatewayBase;
import ec.udla.fintech.gateway.soporte.Tokens;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.reactive.server.EntityExchangeResult;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class LimitePeticionesTest extends PruebaGatewayBase {

    @Test
    void sincronizarTieneUnaRafagaDeCincoPorUsuario() {
        String token = Tokens.cliente(titular);
        List<Integer> estados = new ArrayList<>();
        EntityExchangeResult<byte[]> ultimo = null;
        for (int i = 0; i < 12; i++) {
            ultimo = web.post().uri("/v1/sincronizaciones").header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .exchange().expectBody().returnResult();
            estados.add(ultimo.getStatus().value());
            if (ultimo.getStatus().value() == 429) {
                break;
            }
        }
        assertThat(estados).startsWith(200, 200, 200, 200, 200).endsWith(429);
        assertThat(ultimo.getResponseHeaders().getFirst(HttpHeaders.RETRY_AFTER)).isEqualTo("1");
        assertThat(ultimo.getResponseHeaders().getFirst("X-RateLimit-Remaining")).isEqualTo("0");
        assertThat(new String(ultimo.getResponseBody(), java.nio.charset.StandardCharsets.UTF_8))
                .contains("\"codigo\":\"LIMITE_SUPERADO\"").contains("Demasiadas peticiones; intenta en unos segundos.");

        // El límite de uno no afecta a los demás ni a sus propias consultas
        web.post().uri("/v1/sincronizaciones")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + Tokens.cliente(UUID.randomUUID().toString()))
                .exchange().expectStatus().isOk();
        consultar("/v1/cuentas", token).exchange().expectStatus().isOk()
                .expectHeader().valueEquals("X-RateLimit-Remaining", "39");
    }
}
