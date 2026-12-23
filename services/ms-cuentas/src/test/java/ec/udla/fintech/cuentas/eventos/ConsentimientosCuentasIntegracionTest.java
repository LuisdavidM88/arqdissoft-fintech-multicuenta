package ec.udla.fintech.cuentas.eventos;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import ec.udla.fintech.cuentas.aplicacion.ServicioCuentas;
import ec.udla.fintech.cuentas.aplicacion.SinConsentimientoException;
import ec.udla.fintech.cuentas.cache.CacheSaldos;
import ec.udla.fintech.cuentas.dominio.BancoId;
import ec.udla.fintech.cuentas.persistencia.CuentaVinculada;
import ec.udla.fintech.cuentas.persistencia.CuentaVinculadaRepositorio;
import ec.udla.fintech.cuentas.persistencia.EstadoCuenta;
import ec.udla.fintech.cuentas.persistencia.MovimientoRegistradoRepositorio;
import ec.udla.fintech.cuentas.soporte.Esperar;
import ec.udla.fintech.cuentas.soporte.PruebaIntegracionBase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.AmqpAdmin;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Consentimientos: copia local, eventos por RabbitMQ y borrado de datos al terminar una autorización. */
class ConsentimientosCuentasIntegracionTest extends PruebaIntegracionBase {

    private static final String COLA_ELIMINADOS = "prueba.datos-eliminados";

    @Autowired
    private ServicioCuentas servicio;

    @Autowired
    private CuentaVinculadaRepositorio cuentas;

    @Autowired
    private MovimientoRegistradoRepositorio movimientos;

    @Autowired
    private RabbitTemplate rabbit;

    @Autowired
    private AmqpAdmin admin;

    @Autowired
    private ObjectMapper json;

    @Autowired
    private StringRedisTemplate redis;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private MockMvc mvc;

    @BeforeEach
    void prepararCola() {
        TopicExchange exchange = new TopicExchange(ConfiguracionMensajeria.EXCHANGE_CONSENTIMIENTOS, true, false);
        Queue cola = new Queue(COLA_ELIMINADOS, false);
        admin.declareQueue(cola);
        admin.declareBinding(BindingBuilder.bind(cola).to(exchange).with(ConfiguracionMensajeria.CLAVE_DATOS_ELIMINADOS));
        esperarBandejaVacia();
        admin.purgeQueue(COLA_ELIMINADOS, false);
    }

    private void publicar(String clave, Object evento) {
        rabbit.convertAndSend(ConfiguracionMensajeria.EXCHANGE_CONSENTIMIENTOS, clave, evento);
    }

    private JsonNode leer(Message mensaje) {
        try {
            return json.readTree(mensaje.getBody());
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    @Test
    void sinConsentimientoNoSePuedeVincularYRespondeElCodigoDelContrato() throws Exception {
        UUID titular = autorizado(BancoId.BANCO_A);

        mvc.perform(post("/v1/cuentas").header("X-Titular-Id", titular.toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bancoId\":\"BANCO_B\",\"numeroCuenta\":\"0457812390\"}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("SIN_CONSENTIMIENTO"))
                .andExpect(jsonPath("$.detalle").value("BANCO_B"));
        // El banco ni siquiera se consultó
        assertThat(BANCO_B.getAllServeEvents()).isEmpty();
    }

    @Test
    void elConsentimientoOtorgadoLlegaPorRabbitYPermiteVincular() {
        UUID titular = UUID.randomUUID();
        publicar("consentimiento.otorgado", otorgado(UUID.randomUUID(), titular, BancoId.BANCO_C,
                Set.of("SALDOS", "MOVIMIENTOS"), HOY.plusMonths(3)));

        Esperar.hasta(Duration.ofSeconds(5), () -> !servicio.listar(titular).isEmpty()
                || autorizacionesDe(titular) > 0);
        CuentaVinculada cuenta = servicio.vincular(titular, BancoId.BANCO_C, "7788001122", null);

        assertThat(cuenta.estaActiva()).isTrue();
    }

    private int autorizacionesDe(UUID titular) {
        return jdbc.queryForObject("select count(*) from autorizacion_banco where titular_id = ?", Integer.class, titular);
    }

    @Test
    void revocarPorRabbitBorraLasCuentasYMovimientosDeEseBancoYConfirmaLaEliminacion() {
        UUID titular = UUID.randomUUID();
        autorizar(titular, BancoId.BANCO_A, Set.of("SALDOS", "MOVIMIENTOS"), HOY.plusMonths(6));
        UUID consentimientoB = autorizar(titular, BancoId.BANCO_B, Set.of("SALDOS", "MOVIMIENTOS"), HOY.plusMonths(6));
        CuentaVinculada a = servicio.vincular(titular, BancoId.BANCO_A, "2200456789", null);
        CuentaVinculada b = servicio.vincular(titular, BancoId.BANCO_B, "0457812390", null);
        servicio.sincronizar(a.getId());
        servicio.sincronizar(b.getId());
        assertThat(redis.hasKey(CacheSaldos.clave(b.getId()))).isTrue();

        EventoConsentimiento revocacion = revocado(consentimientoB, titular, BancoId.BANCO_B, Set.of("SALDOS", "MOVIMIENTOS"));
        publicar("consentimiento.revocado", revocacion);

        Esperar.hasta(Duration.ofSeconds(10), () ->
                cuentas.findById(b.getId()).orElseThrow().getEstado() == EstadoCuenta.REVOCADA);
        assertThat(movimientos.countByCuentaId(b.getId())).isZero();
        assertThat(redis.hasKey(CacheSaldos.clave(b.getId()))).isFalse();
        // El otro banco no se toca
        assertThat(cuentas.findById(a.getId()).orElseThrow().estaActiva()).isTrue();
        assertThat(movimientos.countByCuentaId(a.getId())).isEqualTo(10);
        // Ya no se puede volver a vincular el banco revocado
        assertThatThrownBy(() -> servicio.vincular(titular, BancoId.BANCO_B, "0457812390", null))
                .isInstanceOf(SinConsentimientoException.class);

        Message confirmacion = rabbit.receive(COLA_ELIMINADOS, 5000);
        assertThat(confirmacion).isNotNull();
        JsonNode evento = leer(confirmacion);
        assertThat(confirmacion.getMessageProperties().getType()).isEqualTo("DatosEliminados");
        assertThat(evento.get("titularId").asText()).isEqualTo(titular.toString());
        assertThat(evento.get("bancoId").asText()).isEqualTo("BANCO_B");
        assertThat(evento.get("cuentasEliminadas").asInt()).isEqualTo(1);
        assertThat(evento.get("movimientosEliminados").asInt()).isEqualTo(8);
        assertThat(evento.get("soloMovimientos").asBoolean()).isFalse();
        assertThat(new String(confirmacion.getBody(), StandardCharsets.UTF_8)).doesNotContain("0457812390");

        // El mismo evento repetido no vuelve a borrar ni a confirmar
        publicar("consentimiento.revocado", revocacion);
        assertThat(rabbit.receive(COLA_ELIMINADOS, 2000)).isNull();
    }

    @Test
    void unaRevocacionQueLlegaAntesQueSuOtorgamientoNoDejaElBancoAutorizado() {
        UUID titular = UUID.randomUUID();
        UUID consentimiento = UUID.randomUUID();
        autorizaciones.registrar(revocado(consentimiento, titular, BancoId.BANCO_A, Set.of("SALDOS")));
        autorizaciones.registrar(otorgado(consentimiento, titular, BancoId.BANCO_A, Set.of("SALDOS"), HOY.plusMonths(1)));

        assertThatThrownBy(() -> servicio.vincular(titular, BancoId.BANCO_A, "2200456789", null))
                .isInstanceOf(SinConsentimientoException.class);
    }

    @Test
    void conAlcanceSoloSaldosNoSeTraenMovimientos() {
        UUID titular = UUID.randomUUID();
        autorizar(titular, BancoId.BANCO_A, Set.of("SALDOS"), HOY.plusMonths(1));
        CuentaVinculada cuenta = servicio.vincular(titular, BancoId.BANCO_A, "2200456789", null);

        assertThat(servicio.sincronizar(cuenta.getId()).cantidadNuevos()).isZero();

        assertThat(movimientos.countByCuentaId(cuenta.getId())).isZero();
        assertThat(BANCO_A.getAllServeEvents())
                .noneMatch(e -> e.getRequest().getUrl().contains("/transactions"));
    }

    @Test
    void siSeRevocaSoloElAlcanceMovimientosSeBorranLosMovimientosPeroQuedaLaCuenta() {
        UUID titular = UUID.randomUUID();
        autorizar(titular, BancoId.BANCO_C, Set.of("SALDOS"), HOY.plusMonths(6));
        UUID conMovimientos = autorizar(titular, BancoId.BANCO_C, Set.of("MOVIMIENTOS"), HOY.plusMonths(6));
        CuentaVinculada cuenta = servicio.vincular(titular, BancoId.BANCO_C, "7788001122", null);
        servicio.sincronizar(cuenta.getId());
        assertThat(movimientos.countByCuentaId(cuenta.getId())).isEqualTo(7);

        autorizaciones.registrar(revocado(conMovimientos, titular, BancoId.BANCO_C, Set.of("MOVIMIENTOS")));

        assertThat(movimientos.countByCuentaId(cuenta.getId())).isZero();
        assertThat(cuentas.findById(cuenta.getId()).orElseThrow().estaActiva()).isTrue();
        JsonNode evento = leer(rabbit.receive(COLA_ELIMINADOS, 5000));
        assertThat(evento.get("soloMovimientos").asBoolean()).isTrue();
        assertThat(evento.get("cuentasEliminadas").asInt()).isZero();
    }

    @Test
    void unConsentimientoConFechaVencidaYaNoAutorizaAunqueNoLlegueSuEvento() throws Exception {
        UUID titular = UUID.randomUUID();
        autorizar(titular, BancoId.BANCO_A, Set.of("SALDOS", "MOVIMIENTOS"), HOY.plusMonths(6));
        autorizar(titular, BancoId.BANCO_C, Set.of("SALDOS", "MOVIMIENTOS"), HOY.plusMonths(6));
        servicio.vincular(titular, BancoId.BANCO_A, "2200456789", null);
        servicio.vincular(titular, BancoId.BANCO_C, "7788001122", null);
        jdbc.update("update autorizacion_banco set vigente_hasta = ? where titular_id = ? and banco_id = 'BANCO_C'",
                HOY.minusDays(1), titular);

        mvc.perform(post("/v1/sincronizaciones").header("X-Titular-Id", titular.toString()))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.estado").value("PARCIAL"))
                .andExpect(jsonPath("$.bancos[?(@.bancoId == 'BANCO_A')].estado").value("COMPLETADA"))
                .andExpect(jsonPath("$.bancos[?(@.bancoId == 'BANCO_C')].estado").value("SIN_CONSENTIMIENTO"));
    }

    @Test
    void unEventoIncompletoTerminaEnLaColaDeFallidos() {
        String dlq = ConfiguracionMensajeria.COLA_CONSENTIMIENTO_REVOCADO + ".dlq";
        admin.purgeQueue(dlq, false);
        MessageProperties propiedades = new MessageProperties();
        propiedades.setContentType(MessageProperties.CONTENT_TYPE_JSON);
        rabbit.send(ConfiguracionMensajeria.EXCHANGE_CONSENTIMIENTOS, "consentimiento.revocado",
                new Message("{\"tipoEvento\":\"ConsentimientoRevocado\"}".getBytes(StandardCharsets.UTF_8), propiedades));

        assertThat(rabbit.receive(dlq, 10000)).isNotNull();
    }
}
