package ec.udla.fintech.consentimiento.aplicacion;

import ec.udla.fintech.consentimiento.persistencia.CuentaAccesoPorBorrarRepositorio;
import ec.udla.fintech.consentimiento.soporte.Esperar;
import ec.udla.fintech.consentimiento.soporte.PruebaIntegracionBase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

import java.time.Duration;
import java.util.UUID;

import static com.github.tomakehurst.wiremock.client.WireMock.delete;
import static com.github.tomakehurst.wiremock.client.WireMock.deleteRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.noContent;
import static com.github.tomakehurst.wiremock.client.WireMock.notFound;
import static com.github.tomakehurst.wiremock.client.WireMock.serverError;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class BorradoCuentasAccesoIntegracionTest extends PruebaIntegracionBase {

    private static final String REGISTRO_BORRADO =
            "$[?(@.recurso == 'titular/cuenta-de-acceso' && @.actor == 'sistema' && @.accion == 'ELIMINACION')]";

    @Autowired
    private CuentaAccesoPorBorrarRepositorio pendientes;

    @Test
    void laEliminacionAtendidaBorraAlUsuarioEnKeycloak() throws Exception {
        UUID titular = UUID.randomUUID();
        atenderSolicitud(titular, "ELIMINACION", "ATENDIDA");

        Esperar.hasta(Duration.ofSeconds(5), () -> !pendientes.existsById(titular));
        IDENTIDAD.verify(1, deleteRequestedFor(urlEqualTo("/auth/admin/realms/fintech/users/" + titular))
                .withHeader("Authorization", equalTo("Bearer token-del-servicio")));
        mvc.perform(get("/v1/titular/auditoria").header("X-Titular-Id", titular.toString()))
                .andExpect(jsonPath(REGISTRO_BORRADO, hasSize(1)));
    }

    @Test
    void siKeycloakNoRespondeElBorradoQuedaPendienteYSeReintenta() throws Exception {
        UUID titular = UUID.randomUUID();
        String usuario = "/auth/admin/realms/fintech/users/" + titular;
        IDENTIDAD.stubFor(delete(urlEqualTo(usuario)).willReturn(serverError()));
        atenderSolicitud(titular, "ELIMINACION", "ATENDIDA");

        Esperar.hasta(Duration.ofSeconds(5),
                () -> pendientes.findById(titular).map(p -> p.getIntentos() >= 2).orElse(false));
        IDENTIDAD.stubFor(delete(urlEqualTo(usuario)).willReturn(noContent()));
        Esperar.hasta(Duration.ofSeconds(5), () -> !pendientes.existsById(titular));
    }

    @Test
    void unUsuarioQueYaNoExisteSeDaPorBorrado() throws Exception {
        UUID titular = UUID.randomUUID();
        IDENTIDAD.stubFor(delete(urlEqualTo("/auth/admin/realms/fintech/users/" + titular)).willReturn(notFound()));
        atenderSolicitud(titular, "ELIMINACION", "ATENDIDA");
        Esperar.hasta(Duration.ofSeconds(5), () -> !pendientes.existsById(titular));
    }

    @Test
    void unaOposicionOUnRechazoNoBorranAlUsuario() throws Exception {
        UUID conOposicion = UUID.randomUUID();
        UUID rechazado = UUID.randomUUID();
        atenderSolicitud(conOposicion, "OPOSICION", "ATENDIDA");
        atenderSolicitud(rechazado, "ELIMINACION", "RECHAZADA");
        assertThat(pendientes.existsById(conOposicion)).isFalse();
        assertThat(pendientes.existsById(rechazado)).isFalse();
    }

    private void atenderSolicitud(UUID titular, String tipo, String estado) throws Exception {
        String creada = mvc.perform(post("/v1/titular/solicitudes").header("X-Titular-Id", titular.toString())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"tipo\":\"" + tipo + "\"}"))
                .andExpect(status().isAccepted()).andReturn().getResponse().getContentAsString();
        mvc.perform(patch("/v1/titular/solicitudes/" + json.readTree(creada).get("id").asText())
                        .header("X-Titular-Id", UUID.randomUUID().toString()).header("X-Rol", "soporte")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"estado\":\"" + estado + "\",\"respuesta\":\"Prueba\"}"))
                .andExpect(status().isOk());
    }
}
