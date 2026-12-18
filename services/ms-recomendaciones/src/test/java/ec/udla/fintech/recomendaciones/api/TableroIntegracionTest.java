package ec.udla.fintech.recomendaciones.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import ec.udla.fintech.recomendaciones.persistencia.MovimientoRepositorio;
import ec.udla.fintech.recomendaciones.soporte.PruebaIntegracionBase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

/** Flujo por RabbitMQ: consentimientos y movimientos → recálculo → API del tablero, con revocación y caché. */
class TableroIntegracionTest extends PruebaIntegracionBase {

    private static final String T = "X-Titular-Id";
    private static final String AHORRO = "RECOMENDAR_AHORRO";
    private static final String OTORGADO = "ConsentimientoOtorgado";

    @Autowired
    private MovimientoRepositorio movimientos;

    @Autowired
    private ObjectMapper json;

    private UUID titularConLosTresBancos() {
        UUID t = UUID.randomUUID();
        for (String banco : new String[] {"BANCO_A", "BANCO_B", "BANCO_C"}) {
            consentimiento(OTORGADO, UUID.randomUUID(), t, banco, AHORRO);
        }
        movimientosDeLosBancosSimulados(t);
        esperarRecalculo();
        return t;
    }

    @Test
    void losMovimientosDeLosTresBancosProducenLasRecomendacionesDeAhorro() throws Exception {
        UUID t = UUID.randomUUID();
        for (String banco : new String[] {"BANCO_A", "BANCO_B", "BANCO_C"}) {
            consentimiento(OTORGADO, UUID.randomUUID(), t, banco, AHORRO);
        }
        UUID idEvento = UUID.randomUUID();
        UUID movimientoId = UUID.randomUUID();
        movimiento(idEvento, movimientoId, t, "BANCO_B", "DEBITO", "2026-12-10T15:00:00Z", "4.50", "CAFETERIA SWEET");
        movimiento(idEvento, movimientoId, t, "BANCO_B", "DEBITO", "2026-12-10T15:00:00Z", "4.50", "CAFETERIA SWEET");
        movimientosDeLosBancosSimulados(t);
        esperarRecalculo();

        assertThat(movimientos.contar(t)).isEqualTo(26);   // el duplicado no se guardó
        mvc.perform(get("/v1/tablero/recomendaciones").header(T, t.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(4)))
                .andExpect(jsonPath("$[0].estrategia").value("META_AHORRO"))
                .andExpect(jsonPath("$[0].titulo").value("Separa 360,00 USD apenas recibas tus ingresos"))
                .andExpect(jsonPath("$[0].ahorroEstimadoMensual.monto").value(360.0))
                .andExpect(jsonPath("$[0].ahorroEstimadoMensual.moneda").value("USD"))
                .andExpect(jsonPath("$[0].estado").value("NUEVA"))
                .andExpect(jsonPath("$[1].estrategia").value("SUSCRIPCION_DUPLICADA"))
                .andExpect(jsonPath("$[1].titulo").value("Pagas Netflix en dos bancos"))
                .andExpect(jsonPath("$[2].titulo").value("Pagas Spotify en dos bancos"))
                .andExpect(jsonPath("$[3].estrategia").value("GASTO_RECURRENTE"))
                .andExpect(jsonPath("$[3].titulo").value("Tienes 3 suscripciones que suman 42,95 USD al mes"));
    }

    @Test
    void sinConsentimientoParaRecomendarAhorroNoSeUsanLosMovimientos() throws Exception {
        UUID t = UUID.randomUUID();
        // Un consentimiento para otra finalidad no autoriza a este servicio
        consentimiento(OTORGADO, UUID.randomUUID(), t, "BANCO_A", "DETECTAR_MOVIMIENTOS_INUSUALES");
        movimientosDeLosBancosSimulados(t);
        esperarRecalculo();

        mvc.perform(get("/v1/tablero/recomendaciones").header(T, t.toString()))
                .andExpect(jsonPath("$", hasSize(0)));
        mvc.perform(get("/v1/tablero/gastos").param("mes", "2026-12").header(T, t.toString()))
                .andExpect(jsonPath("$.total.monto").value(0))
                .andExpect(jsonPath("$.categorias", hasSize(0)));
    }

    @Test
    void revocarUnBancoBorraSusMovimientosYLasRecomendacionesQueSalianDeEl() throws Exception {
        UUID t = UUID.randomUUID();
        UUID consentimientoB = UUID.randomUUID();
        consentimiento(OTORGADO, UUID.randomUUID(), t, "BANCO_A", AHORRO);
        consentimiento(OTORGADO, consentimientoB, t, "BANCO_B", AHORRO);
        consentimiento(OTORGADO, UUID.randomUUID(), t, "BANCO_C", AHORRO);
        movimientosDeLosBancosSimulados(t);
        esperarRecalculo();

        consentimiento("ConsentimientoRevocado", consentimientoB, t, "BANCO_B", AHORRO);
        esperarRecalculo();
        // Un movimiento del banco B que llega después de la revocación se descarta
        movimiento(t, "BANCO_B", "DEBITO", "2026-12-16T20:00:00Z", "10.99", "NETFLIX.COM SUSCRIPCION");
        // Un "otorgado" repetido del mismo consentimiento no lo reabre
        consentimiento(OTORGADO, consentimientoB, t, "BANCO_B", AHORRO);
        esperarRecalculo();

        assertThat(movimientos.contar(t)).isEqualTo(17);   // solo A (10) y C (7)
        mvc.perform(get("/v1/tablero/recomendaciones").header(T, t.toString()))
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].estrategia").value("META_AHORRO"))
                .andExpect(jsonPath("$[1].titulo").value("Pagas Spotify en dos bancos"));
    }

    @Test
    void cuandoElServicioDeCuentasBorraUnBancoSeBorraLaCopia() throws Exception {
        UUID t = titularConLosTresBancos();

        datosEliminados(t, "BANCO_C");
        esperarRecalculo();

        assertThat(movimientos.contar(t)).isEqualTo(18);
        mvc.perform(get("/v1/tablero/recomendaciones").header(T, t.toString()))
                .andExpect(jsonPath("$[*].titulo").value(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.hasItem("Pagas Spotify en dos bancos"))))
                .andExpect(jsonPath("$[*].titulo").value(org.hamcrest.Matchers.hasItem("Pagas Netflix en dos bancos")));
    }

    @Test
    void elTitularAceptaODescartaYElRecalculoRespetaSuDecision() throws Exception {
        UUID t = titularConLosTresBancos();
        JsonNode lista = json.readTree(mvc.perform(get("/v1/tablero/recomendaciones").header(T, t.toString()))
                .andReturn().getResponse().getContentAsString());
        String meta = lista.get(0).get("id").asText();
        String netflix = lista.get(1).get("id").asText();

        mvc.perform(patch("/v1/tablero/recomendaciones/" + meta).header(T, t.toString())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"estado\":\"ACEPTADA\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.estado").value("ACEPTADA"));
        mvc.perform(patch("/v1/tablero/recomendaciones/" + netflix).header(T, t.toString())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"estado\":\"DESCARTADA\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.estado").value("DESCARTADA"));
        // Datos nuevos: el recálculo actualiza, pero no reactiva la descartada ni cambia la aceptada
        movimiento(t, "BANCO_A", "DEBITO", "2026-12-16T20:00:00Z", "20.00", "UBER TRIP");
        esperarRecalculo();

        mvc.perform(get("/v1/tablero/recomendaciones").header(T, t.toString()))
                .andExpect(jsonPath("$", hasSize(3)))
                .andExpect(jsonPath("$[0].id").value(meta))
                .andExpect(jsonPath("$[0].estado").value("ACEPTADA"))
                .andExpect(jsonPath("$[*].id").value(org.hamcrest.Matchers.not(org.hamcrest.Matchers.hasItem(netflix))));
        mvc.perform(patch("/v1/tablero/recomendaciones/" + meta).header(T, UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"estado\":\"DESCARTADA\"}"))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.codigo").value("NO_EXISTE"));
        mvc.perform(patch("/v1/tablero/recomendaciones/" + meta).header(T, t.toString())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"estado\":\"NUEVA\"}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.codigo").value("SOLICITUD_INVALIDA"));
        mvc.perform(get("/v1/tablero/recomendaciones"))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.codigo").value("NO_AUTENTICADO"));
    }

    @Test
    void losGastosDelMesSeSirvenDesdeRedisHastaQueLleganDatosNuevos() throws Exception {
        UUID t = titularConLosTresBancos();

        mvc.perform(get("/v1/tablero/gastos").param("mes", "2026-12").header(T, t.toString()))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Cache", "MISS"))
                .andExpect(jsonPath("$.mes").value("2026-12"))
                .andExpect(jsonPath("$.total.monto").value(2805.43))
                .andExpect(jsonPath("$.categorias[0].categoria").value("COMPRAS"))
                .andExpect(jsonPath("$.categorias[0].porcentaje").value(65.9))
                .andExpect(jsonPath("$.categorias[1].categoria").value("ALIMENTACION"))
                .andExpect(jsonPath("$.categorias[1].total.monto").value(326.15));
        mvc.perform(get("/v1/tablero/gastos").param("mes", "2026-12").header(T, t.toString()))
                .andExpect(header().string("X-Cache", "HIT"))
                .andExpect(jsonPath("$.total.monto").value(2805.43));

        movimiento(t, "BANCO_A", "DEBITO", "2026-12-16T20:00:00Z", "100.00", "SUPERMAXI EL BOSQUE");
        esperarRecalculo();

        mvc.perform(get("/v1/tablero/gastos").param("mes", "2026-12").header(T, t.toString()))
                .andExpect(header().string("X-Cache", "MISS"))
                .andExpect(jsonPath("$.total.monto").value(2905.43));
        mvc.perform(get("/v1/tablero/gastos").param("mes", "2026-13").header(T, t.toString()))
                .andExpect(status().isBadRequest());
    }
}
