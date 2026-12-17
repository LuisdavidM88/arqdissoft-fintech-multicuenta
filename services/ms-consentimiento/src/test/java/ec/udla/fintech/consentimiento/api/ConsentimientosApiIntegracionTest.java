package ec.udla.fintech.consentimiento.api;

import com.fasterxml.jackson.databind.JsonNode;
import ec.udla.fintech.consentimiento.persistencia.ConsentimientoRepositorio;
import ec.udla.fintech.consentimiento.soporte.PruebaIntegracionBase;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** API /v1/consentimientos contra PostgreSQL y RabbitMQ reales. */
class ConsentimientosApiIntegracionTest extends PruebaIntegracionBase {

    private static final String TITULAR = Identidad.CABECERA_TITULAR;
    private static final LocalDate HOY = LocalDate.now(ZoneId.of("America/Guayaquil"));

    @Autowired
    private ConsentimientoRepositorio consentimientos;

    static String cuerpo(String banco, String finalidad, String alcance, LocalDate hasta, boolean acepta) {
        return """
                {"bancoId":"%s","finalidad":"%s","alcance":%s,"vigenteHasta":"%s","aceptaTerminos":%s}
                """.formatted(banco, finalidad, alcance, hasta, acepta);
    }

    private String otorgar(UUID titular, String banco, String finalidad) throws Exception {
        MvcResult r = mvc.perform(post("/v1/consentimientos").header(TITULAR, titular.toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpo(banco, finalidad, "[\"SALDOS\",\"MOVIMIENTOS\"]", HOY.plusMonths(6), true)))
                .andExpect(status().isCreated())
                .andReturn();
        return json.readTree(r.getResponse().getContentAsString()).get("id").asText();
    }

    @Test
    void otorgaYConsultaUnConsentimientoSoloDelPropioTitular() throws Exception {
        UUID titular = UUID.randomUUID();
        mvc.perform(post("/v1/consentimientos").header(TITULAR, titular.toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpo("BANCO_B", "CONSOLIDAR_SALDOS", "[\"MOVIMIENTOS\",\"SALDOS\"]",
                                HOY.plusMonths(12), true)))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", startsWith("/v1/consentimientos/")))
                .andExpect(jsonPath("$.estado").value("VIGENTE"))
                .andExpect(jsonPath("$.alcance", hasSize(2)))
                .andExpect(jsonPath("$.alcance[0]").value("SALDOS"))
                .andExpect(jsonPath("$.vigenteHasta").value(HOY.plusMonths(12).toString()))
                .andExpect(jsonPath("$.revocadoEn").doesNotExist());
        String id = consentimientos.findByTitularIdOrderByOtorgadoEnDesc(titular).getFirst().getId().toString();

        mvc.perform(get("/v1/consentimientos").header(TITULAR, titular.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].bancoId").value("BANCO_B"));
        mvc.perform(get("/v1/consentimientos/" + id).header(TITULAR, titular.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.finalidad").value("CONSOLIDAR_SALDOS"));
        mvc.perform(get("/v1/consentimientos/" + id).header(TITULAR, UUID.randomUUID().toString()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("NO_EXISTE"));
    }

    @Test
    void rechazaConsentimientosQueNoCumplenLasReglas() throws Exception {
        String titular = UUID.randomUUID().toString();
        String[] invalidos = {
                cuerpo("BANCO_A", "CONSOLIDAR_SALDOS", "[\"SALDOS\"]", HOY.plusMonths(3), false),
                cuerpo("BANCO_A", "CONSOLIDAR_SALDOS", "[\"SALDOS\"]", HOY.plusMonths(12).plusDays(1), true),
                cuerpo("BANCO_A", "CONSOLIDAR_SALDOS", "[\"SALDOS\"]", HOY, true),
                cuerpo("BANCO_A", "CONSOLIDAR_SALDOS", "[]", HOY.plusMonths(3), true),
                cuerpo("BANCO_Z", "CONSOLIDAR_SALDOS", "[\"SALDOS\"]", HOY.plusMonths(3), true),
                cuerpo("BANCO_A", "VENDER_DATOS", "[\"SALDOS\"]", HOY.plusMonths(3), true)
        };
        for (String invalido : invalidos) {
            mvc.perform(post("/v1/consentimientos").header(TITULAR, titular)
                            .contentType(MediaType.APPLICATION_JSON).content(invalido))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.codigo").value("SOLICITUD_INVALIDA"));
        }
        mvc.perform(post("/v1/consentimientos").contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpo("BANCO_A", "CONSOLIDAR_SALDOS", "[\"SALDOS\"]", HOY.plusMonths(3), true)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.codigo").value("NO_AUTENTICADO"));
        assertThat(consentimientos.findByTitularIdOrderByOtorgadoEnDesc(UUID.fromString(titular))).isEmpty();
    }

    @Test
    void soloUnConsentimientoVigentePorBancoYFinalidad() throws Exception {
        UUID titular = UUID.randomUUID();
        String id = otorgar(titular, "BANCO_A", "CONSOLIDAR_SALDOS");

        mvc.perform(post("/v1/consentimientos").header(TITULAR, titular.toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpo("BANCO_A", "CONSOLIDAR_SALDOS", "[\"SALDOS\"]", HOY.plusMonths(1), true)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("CONSENTIMIENTO_YA_VIGENTE"));
        // Otra finalidad para el mismo banco sí se permite
        otorgar(titular, "BANCO_A", "RECOMENDAR_AHORRO");
        // Después de revocar, se puede volver a otorgar
        mvc.perform(delete("/v1/consentimientos/" + id).header(TITULAR, titular.toString()))
                .andExpect(status().isAccepted());
        otorgar(titular, "BANCO_A", "CONSOLIDAR_SALDOS");

        assertThat(consentimientos.findByTitularIdOrderByOtorgadoEnDesc(titular)).hasSize(3);
    }

    @Test
    void laMismaLlaveDeIdempotenciaNoDuplicaElConsentimiento() throws Exception {
        UUID titular = UUID.randomUUID();
        String llave = UUID.randomUUID().toString();
        String peticion = cuerpo("BANCO_C", "DETECTAR_MOVIMIENTOS_INUSUALES", "[\"MOVIMIENTOS\"]", HOY.plusMonths(2), true);
        String[] ids = new String[2];
        for (int i = 0; i < 2; i++) {
            MvcResult r = mvc.perform(post("/v1/consentimientos").header(TITULAR, titular.toString())
                            .header(Identidad.CABECERA_IDEMPOTENCIA, llave)
                            .contentType(MediaType.APPLICATION_JSON).content(peticion))
                    .andExpect(status().isCreated())
                    .andReturn();
            ids[i] = json.readTree(r.getResponse().getContentAsString()).get("id").asText();
        }

        assertThat(ids[1]).isEqualTo(ids[0]);
        assertThat(consentimientos.findByTitularIdOrderByOtorgadoEnDesc(titular)).hasSize(1);
        // Un solo evento ConsentimientoOtorgado
        assertThat(recibirEventos(1500)).hasSize(1);
    }

    @Test
    void revocarPublicaElEventoYQuedaAuditado() throws Exception {
        UUID titular = UUID.randomUUID();
        String id = otorgar(titular, "BANCO_B", "CONSOLIDAR_SALDOS");

        mvc.perform(delete("/v1/consentimientos/" + id).header(TITULAR, titular.toString()))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.estado").value("REVOCADO"))
                .andExpect(jsonPath("$.revocadoEn").isNotEmpty());
        mvc.perform(delete("/v1/consentimientos/" + id).header(TITULAR, titular.toString()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("CONSENTIMIENTO_NO_VIGENTE"));

        List<Message> eventos = recibirEventos(1500);
        assertThat(eventos).extracting(m -> m.getMessageProperties().getReceivedRoutingKey())
                .containsExactly("consentimiento.otorgado", "consentimiento.revocado");
        Message revocado = eventos.get(1);
        JsonNode evento = cuerpo(revocado);
        assertThat(revocado.getMessageProperties().getMessageId()).isEqualTo(evento.get("idEvento").asText());
        assertThat(revocado.getMessageProperties().getType()).isEqualTo("ConsentimientoRevocado");
        assertThat(evento.get("consentimientoId").asText()).isEqualTo(id);
        assertThat(evento.get("titularId").asText()).isEqualTo(titular.toString());
        assertThat(evento.get("bancoId").asText()).isEqualTo("BANCO_B");
        assertThat(evento.get("estado").asText()).isEqualTo("REVOCADO");
        assertThat(evento.get("motivo").asText()).isEqualTo("TITULAR");

        mvc.perform(get("/v1/titular/auditoria").header(TITULAR, titular.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].accion").value("REVOCACION"))
                .andExpect(jsonPath("$[0].recurso").value("consentimiento/BANCO_B"))
                .andExpect(jsonPath("$[0].actor").value("titular"))
                .andExpect(jsonPath("$[1].accion").value("CREACION"));
    }
}
