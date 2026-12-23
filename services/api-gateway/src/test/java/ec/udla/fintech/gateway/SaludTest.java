package ec.udla.fintech.gateway;

import ec.udla.fintech.gateway.soporte.PruebaGatewayBase;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.autoconfigure.actuate.observability.AutoConfigureObservability;
import org.springframework.boot.test.web.server.LocalManagementPort;
import org.springframework.test.web.reactive.server.WebTestClient;

/** Docker y Prometheus consultan el puerto de administración sin token; SeguridadTest comprueba que el 8080 no lo permite. */
@AutoConfigureObservability(tracing = false)
class SaludTest extends PruebaGatewayBase {

    @LocalManagementPort
    int puertoAdministracion;

    @Test
    void laSaludYLasMetricasResponden() {
        WebTestClient administracion = WebTestClient.bindToServer()
                .baseUrl("http://localhost:" + puertoAdministracion).build();
        administracion.get().uri("/actuator/health/liveness").exchange().expectStatus().isOk()
                .expectBody().jsonPath("$.status").isEqualTo("UP");
        administracion.get().uri("/actuator/prometheus").exchange().expectStatus().isOk();
        administracion.get().uri("/v1/cuentas").exchange().expectStatus().isUnauthorized();
    }
}
