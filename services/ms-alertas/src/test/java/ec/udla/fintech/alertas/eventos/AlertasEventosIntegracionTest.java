package ec.udla.fintech.alertas.eventos;

import com.fasterxml.jackson.databind.JsonNode;
import ec.udla.fintech.alertas.persistencia.AlertaRepositorio;
import ec.udla.fintech.alertas.soporte.Esperar;
import ec.udla.fintech.alertas.soporte.PruebaIntegracionBase;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Flujo por RabbitMQ: MovimientoInusual → alerta → AlertaCreada, con reglas, reconocimiento y borrado. */
class AlertasEventosIntegracionTest extends PruebaIntegracionBase {

    private static final String T = "X-Titular-Id";
    private static final String MADRUGADA = "2026-12-14T07:17:00Z";
    private static final String TARDE = "2026-12-14T20:30:00Z";

    @Autowired
    private AlertaRepositorio alertas;

    @Test
    void unMovimientoInusualCreaLaAlertaYPublicaAlertaCreadaConLosDispositivos() throws Exception {
        UUID titular = UUID.randomUUID();
        autorizar(titular, "BANCO_A");
        mvc.perform(post("/v1/alertas/dispositivos").header(T, titular.toString()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"plataforma\":\"ios\",\"tokenPush\":\"ExponentPushToken[abc]\"}")).andExpect(status().isCreated());
        UUID idEvento = UUID.randomUUID();
        String evento = movimientoInusual(idEvento, titular, "BANCO_A", MADRUGADA, "1850.00", "Tecno Import",
                "[\"MONTO_ATIPICO\",\"HORARIO_NOCTURNO\",\"MONTO_ELEVADO\"]");

        publicarMovimientoInusual(evento);
        publicarMovimientoInusual(evento);   // duplicado

        Esperar.hasta(Duration.ofSeconds(10), () -> alertas.countByTitularId(titular) == 1);
        mvc.perform(get("/v1/alertas").header(T, titular.toString()))
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].motivo").value("El monto supera 65 veces tu promedio de 30 días (28,16 USD); "
                        + "Movimiento en horario nocturno (02:17); Monto elevado: 1.850,00 USD"))
                .andExpect(jsonPath("$[0].importe.monto").value(1850.0))
                .andExpect(jsonPath("$[0].importe.moneda").value("USD"))
                .andExpect(jsonPath("$[0].comercio").value("Tecno Import"))
                .andExpect(jsonPath("$[0].leida").value(false));
        List<Message> publicados = recibirAlertasCreadas(2000);
        assertThat(publicados).hasSize(1);
        JsonNode creada = cuerpo(publicados.getFirst());
        assertThat(publicados.getFirst().getMessageProperties().getType()).isEqualTo("AlertaCreada");
        assertThat(creada.get("titularId").asText()).isEqualTo(titular.toString());
        assertThat(creada.get("canales").toString()).isEqualTo("[\"push\",\"correo\"]");
        assertThat(creada.get("dispositivos").get(0).get("tokenPush").asText()).isEqualTo("ExponentPushToken[abc]");
        assertThat(creada.toString()).doesNotContain("correo\":\"").doesNotContain("@");
    }

    @Test
    void lasReglasDelUsuarioDecidenSiSeAlertaYPorQueCanal() throws Exception {
        UUID titular = UUID.randomUUID();
        autorizar(titular, "BANCO_B");
        mvc.perform(post("/v1/reglas").header(T, titular.toString()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"tipo\":\"MONTO_MAXIMO\",\"montoMaximo\":2000,\"canales\":[\"push\"]}")).andExpect(status().isCreated());

        publicarMovimientoInusual(movimientoInusual(UUID.randomUUID(), titular, "BANCO_B", MADRUGADA, "300.00", "Gasolinera",
                "[\"HORARIO_NOCTURNO\"]"));
        publicarMovimientoInusual(movimientoInusual(UUID.randomUUID(), titular, "BANCO_B", TARDE, "2500.00", "Concesionaria",
                "[\"MONTO_ELEVADO\"]"));

        Esperar.hasta(Duration.ofSeconds(10), () -> alertas.countByTitularId(titular) == 1);
        Thread.sleep(500);
        assertThat(alertas.countByTitularId(titular)).isEqualTo(1);
        mvc.perform(get("/v1/alertas").header(T, titular.toString()))
                .andExpect(jsonPath("$[0].comercio").value("Concesionaria"))
                .andExpect(jsonPath("$[0].reglaId").isNotEmpty())
                .andExpect(jsonPath("$[0].motivo").value("El monto supera tu límite de 2.000,00 USD"));
        assertThat(cuerpo(recibirAlertasCreadas(2000).getFirst()).get("canales").toString()).isEqualTo("[\"push\"]");
    }

    @Test
    void reconocerUnaAlertaEnseñaElComercioALaReglaDeComercioNuevo() throws Exception {
        UUID titular = UUID.randomUUID();
        autorizar(titular, "BANCO_C");
        mvc.perform(post("/v1/reglas").header(T, titular.toString()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"tipo\":\"COMERCIO_NUEVO\",\"canales\":[\"push\",\"correo\"]}")).andExpect(status().isCreated());
        publicarMovimientoInusual(movimientoInusual(UUID.randomUUID(), titular, "BANCO_C", TARDE, "1200.00", "Tecno Import",
                "[\"MONTO_ELEVADO\"]"));
        Esperar.hasta(Duration.ofSeconds(10), () -> alertas.countByTitularId(titular) == 1);
        MvcResult lista = mvc.perform(get("/v1/alertas").header(T, titular.toString())).andReturn();
        String alertaId = json.readTree(lista.getResponse().getContentAsString()).get(0).get("id").asText();

        mvc.perform(patch("/v1/alertas/" + alertaId).header(T, titular.toString()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reconocida\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reconocida").value(true))
                .andExpect(jsonPath("$.leida").value(true));
        mvc.perform(patch("/v1/alertas/" + alertaId).header(T, UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON).content("{\"leida\":true}")).andExpect(status().isNotFound());
        mvc.perform(patch("/v1/alertas/" + alertaId).header(T, titular.toString())
                .contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isBadRequest());

        // Otra compra en el mismo comercio (escrito distinto) ya no es "comercio nuevo"
        publicarMovimientoInusual(movimientoInusual(UUID.randomUUID(), titular, "BANCO_C", TARDE, "1300.00", "  TECNO   import ",
                "[\"MONTO_ELEVADO\"]"));
        Thread.sleep(1500);
        assertThat(alertas.countByTitularId(titular)).isEqualTo(1);
        mvc.perform(get("/v1/alertas").param("leida", "false").header(T, titular.toString()))
                .andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void siSeBorranLosDatosDeUnBancoSeBorranSusAlertas() {
        UUID titular = UUID.randomUUID();
        autorizar(titular, "BANCO_A");
        autorizar(titular, "BANCO_B");
        publicarMovimientoInusual(movimientoInusual(UUID.randomUUID(), titular, "BANCO_A", TARDE, "1850.00", "Tecno Import",
                "[\"MONTO_ATIPICO\"]"));
        publicarMovimientoInusual(movimientoInusual(UUID.randomUUID(), titular, "BANCO_B", TARDE, "900.00", "Hotel",
                "[\"MONTO_ATIPICO\"]"));
        Esperar.hasta(Duration.ofSeconds(10), () -> alertas.countByTitularId(titular) == 2);

        String evento = """
                {"idEvento":"%s","tipoEvento":"DatosEliminados","version":1,"ocurridoEn":"2026-12-17T20:00:00Z",
                 "titularId":"%s","bancoId":"BANCO_B","consentimientoId":"%s","cuentasEliminadas":1,
                 "movimientosEliminados":8,"soloMovimientos":false}
                """.formatted(UUID.randomUUID(), titular, UUID.randomUUID());
        MessageProperties propiedades = new MessageProperties();
        propiedades.setContentType(MessageProperties.CONTENT_TYPE_JSON);
        rabbit.send(ConfiguracionMensajeria.EXCHANGE_CONSENTIMIENTOS, "datos.eliminados",
                new Message(evento.getBytes(StandardCharsets.UTF_8), propiedades));

        Esperar.hasta(Duration.ofSeconds(10), () -> alertas.countByTitularId(titular) == 1);
        assertThat(alertas.findAll().stream().filter(a -> a.getTitularId().equals(titular)).findFirst().orElseThrow()
                .getBancoId()).isEqualTo("BANCO_A");
    }

    @Test
    void sinPermisoParaDetectarMovimientosInusualesNoHayAlerta() throws Exception {
        UUID titular = UUID.randomUUID();
        // Un consentimiento para otra finalidad no autoriza a este servicio
        UUID otro = UUID.randomUUID();
        consentimiento("ConsentimientoOtorgado", otro, titular, "BANCO_A", "RECOMENDAR_AHORRO");
        autorizar(titular, "BANCO_C");

        publicarMovimientoInusual(movimientoInusual(UUID.randomUUID(), titular, "BANCO_A", MADRUGADA, "1850.00",
                "Tecno Import", "[\"MONTO_ATIPICO\"]"));
        publicarMovimientoInusual(movimientoInusual(UUID.randomUUID(), titular, "BANCO_C", TARDE, "900.00", "Hotel",
                "[\"MONTO_ATIPICO\"]"));

        Esperar.hasta(Duration.ofSeconds(10), () -> alertas.countByTitularId(titular) == 1);
        Thread.sleep(500);
        assertThat(alertas.countByTitularId(titular)).isEqualTo(1);
        assertThat(consentimientos.estado(otro)).isEmpty();   // ni siquiera se guarda
        mvc.perform(get("/v1/alertas").header(T, titular.toString()))
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].bancoId").value("BANCO_C"));
        assertThat(recibirAlertasCreadas(1000)).hasSize(1);
    }

    @Test
    void revocarElPermisoDeDetectarBorraLasAlertasDelBancoYNoLlegaNingunaMas() throws Exception {
        UUID titular = UUID.randomUUID();
        UUID permiso = autorizar(titular, "BANCO_B");
        publicarMovimientoInusual(movimientoInusual(UUID.randomUUID(), titular, "BANCO_B", TARDE, "112.40", "Megamaxi",
                "[\"MONTO_ATIPICO\"]"));
        Esperar.hasta(Duration.ofSeconds(10), () -> alertas.countByTitularId(titular) == 1);

        consentimiento("ConsentimientoRevocado", permiso, titular, "BANCO_B", "DETECTAR_MOVIMIENTOS_INUSUALES");
        Esperar.hasta(Duration.ofSeconds(10), () -> alertas.countByTitularId(titular) == 0);
        // Un "otorgado" repetido del mismo consentimiento no lo reabre, y un movimiento posterior no genera alerta
        consentimiento("ConsentimientoOtorgado", permiso, titular, "BANCO_B", "DETECTAR_MOVIMIENTOS_INUSUALES");
        publicarMovimientoInusual(movimientoInusual(UUID.randomUUID(), titular, "BANCO_B", MADRUGADA, "500.00",
                "Gasolinera", "[\"MONTO_ATIPICO\"]"));
        Thread.sleep(1500);

        assertThat(alertas.countByTitularId(titular)).isZero();
        assertThat(consentimientos.estado(permiso)).contains("REVOCADO");
    }

    @Test
    void unEventoIncompletoTerminaEnLaColaDeFallidos() {
        String dlq = ConfiguracionMensajeria.COLA_MOVIMIENTO_INUSUAL + ".dlq";
        admin.purgeQueue(dlq, false);

        publicarMovimientoInusual("{\"tipoEvento\":\"MovimientoInusual\",\"senales\":[]}");

        assertThat(rabbit.receive(dlq, 10000)).isNotNull();
    }
}
