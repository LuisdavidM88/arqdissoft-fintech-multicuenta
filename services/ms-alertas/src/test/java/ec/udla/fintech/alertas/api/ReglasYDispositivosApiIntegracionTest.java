package ec.udla.fintech.alertas.api;

import ec.udla.fintech.alertas.persistencia.Dispositivo;
import ec.udla.fintech.alertas.persistencia.DispositivoRepositorio;
import ec.udla.fintech.alertas.soporte.PruebaIntegracionBase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** API /v1/reglas y /v1/alertas/dispositivos. */
class ReglasYDispositivosApiIntegracionTest extends PruebaIntegracionBase {

    private static final String T = Titular.CABECERA;

    @Autowired
    DispositivoRepositorio dispositivos;

    @Test
    void creaReemplazaYEliminaReglasDelPropioTitular() throws Exception {
        String titular = UUID.randomUUID().toString();
        MvcResult creada = mvc.perform(post("/v1/reglas").header(T, titular).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tipo\":\"HORARIO\",\"horaDesde\":\"23:00\",\"horaHasta\":\"06:00\",\"canales\":[\"correo\",\"push\"],\"montoMaximo\":99}"))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", startsWith("/v1/reglas/")))
                .andExpect(jsonPath("$.tipo").value("HORARIO"))
                .andExpect(jsonPath("$.horaDesde").value("23:00"))
                .andExpect(jsonPath("$.montoMaximo").doesNotExist())
                .andExpect(jsonPath("$.canales[0]").value("push"))
                .andExpect(jsonPath("$.activa").value(true))
                .andReturn();
        String id = json.readTree(creada.getResponse().getContentAsString()).get("id").asText();

        mvc.perform(put("/v1/reglas/" + id).header(T, titular).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tipo\":\"MONTO_MAXIMO\",\"montoMaximo\":500,\"canales\":[\"push\"],\"activa\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tipo").value("MONTO_MAXIMO"))
                .andExpect(jsonPath("$.montoMaximo").value(500))
                .andExpect(jsonPath("$.horaDesde").doesNotExist())
                .andExpect(jsonPath("$.activa").value(false));
        mvc.perform(get("/v1/reglas").header(T, titular)).andExpect(jsonPath("$", hasSize(1)));
        mvc.perform(get("/v1/reglas").header(T, UUID.randomUUID().toString())).andExpect(jsonPath("$", hasSize(0)));
        mvc.perform(delete("/v1/reglas/" + id).header(T, UUID.randomUUID().toString())).andExpect(status().isNotFound());
        mvc.perform(delete("/v1/reglas/" + id).header(T, titular)).andExpect(status().isNoContent());
        mvc.perform(get("/v1/reglas").header(T, titular)).andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void rechazaReglasIncompletas() throws Exception {
        String titular = UUID.randomUUID().toString();
        for (String invalida : new String[]{
                "{\"tipo\":\"MONTO_MAXIMO\",\"canales\":[\"push\"]}",
                "{\"tipo\":\"MONTO_MAXIMO\",\"montoMaximo\":0,\"canales\":[\"push\"]}",
                "{\"tipo\":\"HORARIO\",\"horaDesde\":\"23:00\",\"canales\":[\"push\"]}",
                "{\"tipo\":\"HORARIO\",\"horaDesde\":\"25:00\",\"horaHasta\":\"06:00\",\"canales\":[\"push\"]}",
                "{\"tipo\":\"HORARIO\",\"horaDesde\":\"06:00\",\"horaHasta\":\"06:00\",\"canales\":[\"push\"]}",
                "{\"tipo\":\"COMERCIO_NUEVO\",\"canales\":[]}",
                "{\"tipo\":\"COMERCIO_NUEVO\",\"canales\":[\"sms\"]}",
                "{\"tipo\":\"OTRA\",\"canales\":[\"push\"]}"}) {
            mvc.perform(post("/v1/reglas").header(T, titular).contentType(MediaType.APPLICATION_JSON).content(invalida))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.codigo").value("SOLICITUD_INVALIDA"));
        }
        mvc.perform(get("/v1/reglas")).andExpect(status().isUnauthorized());
    }

    @Test
    void registraDispositivosSinDuplicarlos() throws Exception {
        String titular = UUID.randomUUID().toString();
        String cuerpo = "{\"plataforma\":\"android\",\"tokenPush\":\"ExponentPushToken[prueba-123]\"}";
        mvc.perform(post("/v1/alertas/dispositivos").header(T, titular).contentType(MediaType.APPLICATION_JSON).content(cuerpo))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.plataforma").value("android"))
                .andExpect(jsonPath("$.tokenPush").doesNotExist());
        mvc.perform(post("/v1/alertas/dispositivos").header(T, titular).contentType(MediaType.APPLICATION_JSON).content(cuerpo))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("DISPOSITIVO_YA_REGISTRADO"));
        mvc.perform(post("/v1/alertas/dispositivos").header(T, titular).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"plataforma\":\"windows\",\"tokenPush\":\"x\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void siOtraPersonaUsaElTelefonoLaAnteriorDejaDeRecibirAvisosAhi() throws Exception {
        UUID primera = UUID.randomUUID();
        UUID segunda = UUID.randomUUID();
        for (String token : List.of("compartido", "propio")) {
            registrar(primera, token);
        }
        registrar(segunda, "compartido");

        assertThat(dispositivos.findByTitularIdOrderByRegistradoEn(primera)).extracting(Dispositivo::getTokenPush)
                .containsExactly("ExponentPushToken[propio]");
        assertThat(dispositivos.findByTitularIdOrderByRegistradoEn(segunda)).hasSize(1);
    }

    private void registrar(UUID titular, String token) throws Exception {
        mvc.perform(post("/v1/alertas/dispositivos").header(T, titular).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"plataforma\":\"ios\",\"tokenPush\":\"ExponentPushToken[" + token + "]\"}"))
                .andExpect(status().isCreated());
    }
}
