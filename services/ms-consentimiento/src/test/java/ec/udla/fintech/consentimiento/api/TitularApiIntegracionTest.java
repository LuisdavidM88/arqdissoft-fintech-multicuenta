package ec.udla.fintech.consentimiento.api;

import com.fasterxml.jackson.databind.JsonNode;
import ec.udla.fintech.consentimiento.persistencia.PerfilTitularRepositorio;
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

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Derechos del titular: acceso, portabilidad, rectificación, eliminación y auditoría. */
class TitularApiIntegracionTest extends PruebaIntegracionBase {

    private static final String TITULAR = Identidad.CABECERA_TITULAR;
    private static final String ROL = Identidad.CABECERA_ROL;
    private static final LocalDate HOY = LocalDate.now(ZoneId.of("America/Guayaquil"));

    @Autowired
    private PerfilTitularRepositorio perfiles;

    private static String cuentasDe(String banco) {
        return """
                {"saldoConsolidado":{"monto":1380.77,"moneda":"USD"},"cuentas":[{"id":"6f1c0d2a-1111-4c3b-8e21-5f0a7d9c1e44",
                "bancoId":"%s","tipo":"AHORROS","numeroEnmascarado":"****6789","alias":"Ahorros, sueldo",
                "saldo":{"monto":1380.77,"moneda":"USD"},"fuenteSaldo":"BANCO","esReciente":true,
                "vinculadaEn":"2026-12-17T15:00:00Z"}]}
                """.formatted(banco);
    }

    private void otorgar(UUID titular, String banco) throws Exception {
        mvc.perform(post("/v1/consentimientos").header(TITULAR, titular.toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ConsentimientosApiIntegracionTest.cuerpo(banco, "CONSOLIDAR_SALDOS", "[\"SALDOS\"]",
                                HOY.plusMonths(6), true)))
                .andExpect(status().isCreated());
    }

    @Test
    void accesoDevuelveDatosConsentimientosYCuentasDelServicioDeCuentas() throws Exception {
        UUID titular = UUID.randomUUID();
        SERVICIO_CUENTAS.stubFor(com.github.tomakehurst.wiremock.client.WireMock.get(urlEqualTo("/v1/cuentas"))
                .willReturn(okJson(cuentasDe("BANCO_A"))));
        otorgar(titular, "BANCO_A");
        mvc.perform(patch("/v1/titular/datos").header(TITULAR, titular.toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nombre\":\"David Morales\",\"correo\":\"David@Ejemplo.ec\",\"telefono\":\"+593991234567\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.correo").value("david@ejemplo.ec"));

        mvc.perform(get("/v1/titular/datos").header(TITULAR, titular.toString()))
                .andExpect(status().isOk())
                .andExpect(header().doesNotExist(TitularControlador.CABECERA_DATOS_PARCIALES))
                .andExpect(jsonPath("$.titularId").value(titular.toString()))
                .andExpect(jsonPath("$.nombre").value("David Morales"))
                .andExpect(jsonPath("$.telefono").value("+593991234567"))
                .andExpect(jsonPath("$.consentimientos", hasSize(1)))
                .andExpect(jsonPath("$.cuentas", hasSize(1)))
                .andExpect(jsonPath("$.cuentas[0].numeroEnmascarado").value("****6789"))
                .andExpect(jsonPath("$.generadoEn").isNotEmpty());

        SERVICIO_CUENTAS.verify(getRequestedFor(urlEqualTo("/v1/cuentas")).withHeader("X-Titular-Id",
                equalTo(titular.toString())));
        mvc.perform(get("/v1/titular/auditoria").header(TITULAR, titular.toString()))
                .andExpect(jsonPath("$[0].accion").value("CONSULTA"))
                .andExpect(jsonPath("$[0].recurso").value("titular/datos"))
                .andExpect(jsonPath("$[1].accion").value("MODIFICACION"))
                .andExpect(jsonPath("$[1].detalle").value("Campos: nombre, correo, telefono"));
    }

    @Test
    void portabilidadEnCsvYAuditadaComoExportacion() throws Exception {
        UUID titular = UUID.randomUUID();
        SERVICIO_CUENTAS.stubFor(com.github.tomakehurst.wiremock.client.WireMock.get(urlEqualTo("/v1/cuentas"))
                .willReturn(okJson(cuentasDe("BANCO_C"))));
        otorgar(titular, "BANCO_C");

        MvcResult r = mvc.perform(get("/v1/titular/datos").param("formato", "csv").header(TITULAR, titular.toString()))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("text/csv"))
                .andExpect(header().string("Content-Disposition", containsString("mis-datos.csv")))
                .andReturn();
        String csv = r.getResponse().getContentAsString();
        assertThat(csv.lines().findFirst()).contains(ExportadorCsv.ENCABEZADO);
        assertThat(csv).contains("consentimiento,").contains("BANCO_C").contains("CONSOLIDAR_SALDOS (SALDOS)")
                .contains("\"AHORROS ****6789 Ahorros, sueldo\"").contains("1380.77 USD");

        mvc.perform(get("/v1/titular/auditoria").header(TITULAR, titular.toString()))
                .andExpect(jsonPath("$[0].accion").value("EXPORTACION"));
        mvc.perform(get("/v1/titular/datos").param("formato", "xml").header(TITULAR, titular.toString()))
                .andExpect(status().isBadRequest());
    }

    @Test
    void siElServicioDeCuentasNoRespondeEntregaRespuestaParcial() throws Exception {
        UUID titular = UUID.randomUUID();
        SERVICIO_CUENTAS.stubFor(com.github.tomakehurst.wiremock.client.WireMock.get(urlEqualTo("/v1/cuentas"))
                .willReturn(aResponse().withFixedDelay(3000).withStatus(200)));
        otorgar(titular, "BANCO_A");

        long inicio = System.currentTimeMillis();
        mvc.perform(get("/v1/titular/datos").header(TITULAR, titular.toString()))
                .andExpect(status().isOk())
                .andExpect(header().string(TitularControlador.CABECERA_DATOS_PARCIALES, "cuentas"))
                .andExpect(jsonPath("$.consentimientos", hasSize(1)))
                .andExpect(jsonPath("$.cuentas").doesNotExist());

        assertThat(System.currentTimeMillis() - inicio).isLessThan(2900);
    }

    @Test
    void laFuncionNotificadoraObtieneSoloElCorreoYLaConsultaQuedaAuditada() throws Exception {
        UUID titular = UUID.randomUUID();
        mvc.perform(get("/internal/v1/titulares/" + titular + "/contacto").header("X-Servicio", "fn-notificador"))
                .andExpect(status().isNotFound());
        mvc.perform(patch("/v1/titular/datos").header(TITULAR, titular.toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nombre\":\"Ana\",\"correo\":\"ana@ejemplo.ec\",\"telefono\":\"+593991112233\"}"))
                .andExpect(status().isOk());

        mvc.perform(get("/internal/v1/titulares/" + titular + "/contacto").header("X-Servicio", "fn-notificador"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.correo").value("ana@ejemplo.ec"))
                .andExpect(jsonPath("$.nombre").value("Ana"))
                .andExpect(jsonPath("$.telefono").doesNotExist());
        mvc.perform(get("/internal/v1/titulares/" + titular + "/contacto"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/v1/titular/auditoria").header(TITULAR, titular.toString()))
                .andExpect(jsonPath("$[0].accion").value("CONSULTA"))
                .andExpect(jsonPath("$[0].actor").value("fn-notificador"))
                .andExpect(jsonPath("$[0].recurso").value("titular/contacto"));
    }

    @Test
    void rectificacionValidaLosCampos() throws Exception {
        String titular = UUID.randomUUID().toString();
        for (String invalido : new String[]{"{}", "{\"telefono\":\"abc\"}", "{\"correo\":\"no-es-correo\"}",
                "{\"nombre\":\"" + "x".repeat(81) + "\"}"}) {
            mvc.perform(patch("/v1/titular/datos").header(TITULAR, titular)
                            .contentType(MediaType.APPLICATION_JSON).content(invalido))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.codigo").value("SOLICITUD_INVALIDA"));
        }
    }

    @Test
    void eliminacionAtendidaPorSoporteRevocaTodoYAnonimizaAlTitular() throws Exception {
        UUID titular = UUID.randomUUID();
        UUID analista = UUID.randomUUID();
        otorgar(titular, "BANCO_A");
        otorgar(titular, "BANCO_B");
        mvc.perform(patch("/v1/titular/datos").header(TITULAR, titular.toString())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"nombre\":\"Titular de prueba\"}"))
                .andExpect(status().isOk());
        recibirEventos(1000);

        MvcResult creada = mvc.perform(post("/v1/titular/solicitudes").header(TITULAR, titular.toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tipo\":\"ELIMINACION\",\"motivo\":\"Ya no uso la aplicación\"}"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.estado").value("RECIBIDA"))
                .andReturn();
        String id = json.readTree(creada.getResponse().getContentAsString()).get("id").asText();

        // El cliente no puede atender su propia solicitud
        mvc.perform(patch("/v1/titular/solicitudes/" + id).header(TITULAR, titular.toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"estado\":\"ATENDIDA\",\"respuesta\":\"ok\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.codigo").value("SIN_PERMISO"));
        // Soporte ve la solicitud, la revisa y la atiende
        mvc.perform(get("/v1/titular/solicitudes").param("estado", "RECIBIDA")
                        .header(TITULAR, analista.toString()).header(ROL, "soporte"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == '" + id + "')]", hasSize(1)));
        mvc.perform(patch("/v1/titular/solicitudes/" + id).header(TITULAR, analista.toString()).header(ROL, "soporte")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"estado\":\"EN_REVISION\",\"respuesta\":\"Revisando la identidad\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.atendidaEn").doesNotExist());
        mvc.perform(patch("/v1/titular/solicitudes/" + id).header(TITULAR, analista.toString()).header(ROL, "soporte")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"estado\":\"ATENDIDA\",\"respuesta\":\"Datos eliminados\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("ATENDIDA"))
                .andExpect(jsonPath("$.atendidaEn").isNotEmpty());
        mvc.perform(patch("/v1/titular/solicitudes/" + id).header(TITULAR, analista.toString()).header(ROL, "soporte")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"estado\":\"RECHAZADA\",\"respuesta\":\"tarde\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("SOLICITUD_CERRADA"));

        List<Message> eventos = recibirEventos(1500);
        assertThat(eventos).hasSize(2);
        for (Message m : eventos) {
            JsonNode evento = cuerpo(m);
            assertThat(m.getMessageProperties().getReceivedRoutingKey()).isEqualTo("consentimiento.revocado");
            assertThat(evento.get("motivo").asText()).isEqualTo("SOLICITUD_ELIMINACION");
        }
        assertThat(perfiles.findById(titular)).hasValueSatisfying(p -> assertThat(p.getNombre()).isNull());
        mvc.perform(get("/v1/consentimientos").param("estado", "VIGENTE").header(TITULAR, titular.toString()))
                .andExpect(jsonPath("$", hasSize(0)));
        mvc.perform(get("/v1/titular/auditoria").header(TITULAR, titular.toString()))
                .andExpect(jsonPath("$[?(@.accion == 'ELIMINACION' && @.actor == 'soporte:" + analista + "')]",
                        hasSize(1)));
    }

    @Test
    void laAuditoriaDeOtroTitularSoloLaVeSoporteYQuedaRegistrado() throws Exception {
        UUID titular = UUID.randomUUID();
        UUID otro = UUID.randomUUID();
        UUID analista = UUID.randomUUID();
        otorgar(titular, "BANCO_A");

        mvc.perform(get("/v1/titular/auditoria").param("titularId", titular.toString())
                        .header(TITULAR, otro.toString()))
                .andExpect(status().isForbidden());
        mvc.perform(get("/v1/titular/auditoria").header(TITULAR, analista.toString()).header(ROL, "soporte"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/v1/titular/auditoria").param("titularId", titular.toString())
                        .param("desde", HOY.toString()).param("hasta", HOY.plusDays(1).toString())
                        .header(TITULAR, analista.toString()).header(ROL, "soporte"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].accion").value("CREACION"));
        mvc.perform(get("/v1/titular/auditoria").param("tamanoPagina", "101").header(TITULAR, titular.toString()))
                .andExpect(status().isBadRequest());

        // El titular ve que el analista consultó su auditoría
        mvc.perform(get("/v1/titular/auditoria").header(TITULAR, titular.toString()))
                .andExpect(jsonPath("$[0].accion").value("CONSULTA"))
                .andExpect(jsonPath("$[0].actor").value("soporte:" + analista))
                .andExpect(jsonPath("$[0].recurso").value("auditoria"));
    }
}
