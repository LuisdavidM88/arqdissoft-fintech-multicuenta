package ec.udla.fintech.cuentas.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import ec.udla.fintech.cuentas.cache.CacheSaldos;
import ec.udla.fintech.cuentas.dominio.BancoId;
import ec.udla.fintech.cuentas.soporte.PruebaIntegracionBase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.UUID;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.any;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathMatching;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** API REST del servicio de cuentas según el contrato publicado en SwaggerHub. */
class ApiCuentasIntegracionTest extends PruebaIntegracionBase {

    private static final String CABECERA = "X-Titular-Id";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper json;

    @Autowired
    private StringRedisTemplate redis;

    private String vincular(UUID titular, String banco, String numero) throws Exception {
        MvcResult resultado = mvc.perform(post("/v1/cuentas").header(CABECERA, titular.toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bancoId\":\"" + banco + "\",\"numeroCuenta\":\"" + numero + "\",\"alias\":\"Prueba\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        return json.readTree(resultado.getResponse().getContentAsString()).get("id").asText();
    }

    @Test
    void sinIdentidadDelTitularResponde401ConElEsquemaDeError() throws Exception {
        mvc.perform(get("/v1/cuentas"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.codigo").value("NO_AUTENTICADO"))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.ruta").value("/v1/cuentas"))
                .andExpect(jsonPath("$.fecha").exists());
    }

    @Test
    void vinculaListaYConsultaUnaCuentaSinExponerElNumero() throws Exception {
        UUID titular = autorizado(BancoId.values());
        MvcResult creada = mvc.perform(post("/v1/cuentas").header(CABECERA, titular.toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bancoId\":\"BANCO_A\",\"numeroCuenta\":\"2200456789\",\"alias\":\"Ahorros sueldo\"}"))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.numeroEnmascarado").value("****6789"))
                .andExpect(jsonPath("$.tipo").value("AHORROS"))
                .andExpect(jsonPath("$.saldo.monto").value(1380.77))
                .andExpect(jsonPath("$.fuenteSaldo").value("BANCO"))
                .andReturn();
        assertThat(creada.getResponse().getContentAsString()).doesNotContain("2200456789");
        String id = json.readTree(creada.getResponse().getContentAsString()).get("id").asText();
        vincular(titular, "BANCO_C", "7788001122");

        mvc.perform(get("/v1/cuentas").header(CABECERA, titular.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cuentas", hasSize(2)))
                .andExpect(jsonPath("$.saldoConsolidado.monto").value(2093.68))
                .andExpect(jsonPath("$.saldoConsolidado.moneda").value("USD"));
        mvc.perform(get("/v1/cuentas/" + id).header(CABECERA, titular.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.alias").value("Ahorros sueldo"));
        mvc.perform(get("/v1/cuentas/" + id).header(CABECERA, UUID.randomUUID().toString()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("NO_EXISTE"));
    }

    @Test
    void rechazaDatosInvalidosCuentasDuplicadasYCuentasQueElBancoNoReconoce() throws Exception {
        UUID titular = autorizado(BancoId.values());
        mvc.perform(post("/v1/cuentas").header(CABECERA, titular.toString()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bancoId\":\"BANCO_A\",\"numeroCuenta\":\"12-34\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("SOLICITUD_INVALIDA"));
        vincular(titular, "BANCO_B", "0457812390");
        mvc.perform(post("/v1/cuentas").header(CABECERA, titular.toString()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bancoId\":\"BANCO_B\",\"numeroCuenta\":\"0457812390\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("CUENTA_YA_VINCULADA"));
        mvc.perform(post("/v1/cuentas").header(CABECERA, titular.toString()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bancoId\":\"BANCO_C\",\"numeroCuenta\":\"0000000000\"}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("CUENTA_NO_ENCONTRADA_EN_BANCO"));
    }

    @Test
    void repetirUnaPeticionConLaMismaLlaveDevuelveElResultadoOriginal() throws Exception {
        UUID titular = autorizado(BancoId.values());
        String llave = UUID.randomUUID().toString();
        String cuentaId = null;
        for (int intento = 0; intento < 2; intento++) {
            String cuerpo = mvc.perform(post("/v1/cuentas").header(CABECERA, titular.toString())
                            .header("Idempotency-Key", llave).contentType(MediaType.APPLICATION_JSON)
                            .content("{\"bancoId\":\"BANCO_A\",\"numeroCuenta\":\"2200456789\"}"))
                    .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
            String id = json.readTree(cuerpo).get("id").asText();
            assertThat(cuentaId == null || cuentaId.equals(id)).isTrue();
            cuentaId = id;
        }
        String sincronizacionId = null;
        for (int intento = 0; intento < 2; intento++) {
            String cuerpo = mvc.perform(post("/v1/sincronizaciones").header(CABECERA, titular.toString())
                            .header("Idempotency-Key", llave))
                    .andExpect(status().isAccepted())
                    .andExpect(jsonPath("$.bancos[0].movimientosNuevos").value(10))
                    .andReturn().getResponse().getContentAsString();
            String id = json.readTree(cuerpo).get("id").asText();
            assertThat(sincronizacionId == null || sincronizacionId.equals(id)).isTrue();
            sincronizacionId = id;
        }
        // La llave de un titular no sirve para otro
        mvc.perform(post("/v1/sincronizaciones").header(CABECERA, UUID.randomUUID().toString())
                        .header("Idempotency-Key", llave))
                .andExpect(status().isAccepted()).andExpect(jsonPath("$.bancos", hasSize(0)));
        mvc.perform(post("/v1/sincronizaciones").header(CABECERA, titular.toString())
                .header("Idempotency-Key", "no-es-uuid")).andExpect(status().isBadRequest());
    }

    @Test
    void sincronizaYListaMovimientosPaginadosYFiltrados() throws Exception {
        UUID titular = autorizado(BancoId.values());
        String cuentaId = vincular(titular, "BANCO_A", "2200456789");

        MvcResult sincronizacion = mvc.perform(post("/v1/sincronizaciones").header(CABECERA, titular.toString()))
                .andExpect(status().isAccepted())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.estado").value("COMPLETADA"))
                .andExpect(jsonPath("$.bancos[0].bancoId").value("BANCO_A"))
                .andExpect(jsonPath("$.bancos[0].movimientosNuevos").value(10))
                .andReturn();
        JsonNode cuerpo = json.readTree(sincronizacion.getResponse().getContentAsString());
        mvc.perform(get("/v1/sincronizaciones/" + cuerpo.get("id").asText()).header(CABECERA, titular.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("COMPLETADA"));

        mvc.perform(get("/v1/cuentas/" + cuentaId + "/movimientos?tamanoPagina=4").header(CABECERA, titular.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(10))
                .andExpect(jsonPath("$.elementos", hasSize(4)))
                .andExpect(jsonPath("$.elementos[0].descripcion").value("SUPERMAXI EL BOSQUE"))
                .andExpect(jsonPath("$.elementos[0].importe.monto").value(73.10));
        mvc.perform(get("/v1/cuentas/" + cuentaId + "/movimientos?desde=2026-12-14&hasta=2026-12-15")
                        .header(CABECERA, titular.toString()))
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.elementos[0].comercio").value("Tecno Import"));
        mvc.perform(get("/v1/movimientos?tipo=CREDITO").header(CABECERA, titular.toString()))
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.elementos[0].descripcion").value("ACREDITACION NOMINA"));
        mvc.perform(get("/v1/movimientos?desde=2026-12-20&hasta=2026-12-01").header(CABECERA, titular.toString()))
                .andExpect(status().isBadRequest());
    }

    @Test
    void conUnBancoCaidoLaSincronizacionEsParcialYElSaldoSaleDelRespaldo() throws Exception {
        UUID titular = autorizado(BancoId.values());
        vincular(titular, "BANCO_A", "2200456789");
        String cuentaB = vincular(titular, "BANCO_B", "0457812390");
        BANCO_B.stubFor(any(urlPathMatching("/bancob/.*")).atPriority(1).willReturn(aResponse().withStatus(503)));

        mvc.perform(post("/v1/sincronizaciones").header(CABECERA, titular.toString()))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.estado").value("PARCIAL"))
                .andExpect(jsonPath("$.bancos[?(@.bancoId=='BANCO_A')].estado").value("COMPLETADA"))
                .andExpect(jsonPath("$.bancos[?(@.bancoId=='BANCO_B')].estado").value("BANCO_NO_DISPONIBLE"));

        redis.delete(CacheSaldos.clave(UUID.fromString(cuentaB)));
        mvc.perform(get("/v1/cuentas/" + cuentaB).header(CABECERA, titular.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fuenteSaldo").value("CACHE"))
                .andExpect(jsonPath("$.esReciente").value(false))
                .andExpect(jsonPath("$.saldo.monto").value(2164.38));
    }

    @Test
    void desvincularEliminaLaCuentaYSusMovimientos() throws Exception {
        UUID titular = autorizado(BancoId.values());
        String cuentaId = vincular(titular, "BANCO_C", "7788001122");
        mvc.perform(post("/v1/sincronizaciones").header(CABECERA, titular.toString())).andExpect(status().isAccepted());

        mvc.perform(delete("/v1/cuentas/" + cuentaId).header(CABECERA, titular.toString()))
                .andExpect(status().isNoContent());

        mvc.perform(get("/v1/cuentas/" + cuentaId).header(CABECERA, titular.toString()))
                .andExpect(status().isNotFound());
        mvc.perform(get("/v1/movimientos").header(CABECERA, titular.toString()))
                .andExpect(jsonPath("$.total").value(0));
        assertThat(redis.hasKey(CacheSaldos.clave(UUID.fromString(cuentaId)))).isFalse();
    }

    @Test
    void exponeElEstadoDeLosCircuitosEnActuator() throws Exception {
        mvc.perform(get("/actuator/circuitbreakers"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.circuitBreakers['banco-a'].state").value("CLOSED"))
                .andExpect(jsonPath("$.circuitBreakers['banco-b'].state").value("CLOSED"))
                .andExpect(jsonPath("$.circuitBreakers['banco-c'].state").value("CLOSED"));
    }
}
