package ec.udla.fintech.cuentas.eventos;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import ec.udla.fintech.cuentas.aplicacion.ServicioCuentas;
import ec.udla.fintech.cuentas.dominio.BancoId;
import ec.udla.fintech.cuentas.dominio.BancoNoDisponibleException;
import ec.udla.fintech.cuentas.persistencia.CuentaVinculada;
import ec.udla.fintech.cuentas.soporte.PruebaIntegracionBase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.AmqpAdmin;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.IllegalTransactionStateException;

import java.io.IOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.any;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathMatching;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Publicación de MovimientoNuevo en el exchange fm.movimientos de un RabbitMQ real. */
class EventosMovimientoIntegracionTest extends PruebaIntegracionBase {

    private static final String COLA = "prueba.movimiento-nuevo";

    @Autowired
    private ServicioCuentas servicio;

    @Autowired
    private RabbitTemplate rabbit;

    @Autowired
    private AmqpAdmin admin;

    @Autowired
    private BandejaSalida bandeja;

    @Autowired
    private ObjectMapper json;

    @BeforeEach
    void prepararCola() {
        TopicExchange exchange = new TopicExchange(ConfiguracionMensajeria.EXCHANGE_MOVIMIENTOS, true, false);
        Queue cola = new Queue(COLA, false);
        admin.declareExchange(exchange);
        admin.declareQueue(cola);
        admin.declareBinding(BindingBuilder.bind(cola).to(exchange).with(ConfiguracionMensajeria.CLAVE_MOVIMIENTO_NUEVO));
        esperarBandejaVacia();
        admin.purgeQueue(COLA, false);
    }

    private List<Message> recibirTodos(long esperaMs) {
        List<Message> mensajes = new ArrayList<>();
        Message mensaje;
        while ((mensaje = rabbit.receive(COLA, esperaMs)) != null) {
            mensajes.add(mensaje);
        }
        return mensajes;
    }

    @Test
    void publicaUnEventoPorCadaMovimientoNuevoConSuContextoDeGasto() throws IOException {
        UUID titular = autorizado(BancoId.values());
        CuentaVinculada cuenta = servicio.vincular(titular, BancoId.BANCO_A, "2200456789", null);

        servicio.sincronizar(cuenta.getId());
        List<Message> mensajes = recibirTodos(3000);

        assertThat(mensajes).hasSize(10);
        JsonNode atipico = null;
        for (Message m : mensajes) {
            JsonNode evento = json.readTree(m.getBody());
            assertThat(m.getMessageProperties().getMessageId()).isEqualTo(evento.get("idEvento").asText());
            assertThat(m.getMessageProperties().getType()).isEqualTo("MovimientoNuevo");
            assertThat(evento.get("titularId").asText()).isEqualTo(titular.toString());
            assertThat(evento.toString()).doesNotContain("2200456789");
            if ("A-20261214-009".equals(evento.get("idExterno").asText())) {
                atipico = evento;
            }
        }
        assertThat(atipico).isNotNull();
        assertThat(atipico.get("tipo").asText()).isEqualTo("DEBITO");
        assertThat(atipico.get("monto").decimalValue()).isEqualByComparingTo("1850.00");
        assertThat(atipico.get("comercio").asText()).isEqualTo("Tecno Import");
        // Débitos de los 30 días anteriores: 86.45 + 10.99 + 7.80 + 25.00 + 5.99 + 18.60 + 42.30 = 197.13 / 7
        assertThat(atipico.at("/contexto/cantidadDebitos30Dias").asInt()).isEqualTo(7);
        assertThat(atipico.at("/contexto/promedioDebito30Dias").decimalValue()).isEqualByComparingTo("28.16");
        // Lo ya publicado no se conserva en la bandeja de salida
        esperarBandejaVacia();
    }

    @Test
    void unEventoSoloSePuedeGuardarDentroDeLaTransaccionDeSusDatos() {
        EventoDatosEliminados evento = new EventoDatosEliminados(UUID.randomUUID(), EventoDatosEliminados.TIPO, 1,
                Instant.now(), UUID.randomUUID(), BancoId.BANCO_A, UUID.randomUUID(), 1, 1, false);

        assertThatThrownBy(() -> bandeja.guardar(evento)).isInstanceOf(IllegalTransactionStateException.class);
    }

    @Test
    void noPublicaNadaCuandoNoHayMovimientosNuevos() {
        CuentaVinculada cuenta = servicio.vincular(autorizado(BancoId.BANCO_C), BancoId.BANCO_C, "7788001122", null);
        servicio.sincronizar(cuenta.getId());
        assertThat(recibirTodos(2000)).hasSize(7);

        servicio.sincronizar(cuenta.getId());

        assertThat(recibirTodos(1500)).isEmpty();
    }

    @Test
    void noPublicaNadaSiLaSincronizacionFalla() {
        CuentaVinculada cuenta = servicio.vincular(autorizado(BancoId.BANCO_A), BancoId.BANCO_A, "2200456789", null);
        BANCO_A.stubFor(any(urlPathMatching("/api/v2/.*/transactions")).atPriority(1)
                .willReturn(aResponse().withStatus(503)));

        assertThatThrownBy(() -> servicio.sincronizar(cuenta.getId())).isInstanceOf(BancoNoDisponibleException.class);

        assertThat(recibirTodos(1500)).isEmpty();
    }
}
