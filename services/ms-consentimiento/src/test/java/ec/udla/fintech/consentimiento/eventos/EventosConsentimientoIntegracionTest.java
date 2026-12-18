package ec.udla.fintech.consentimiento.eventos;

import com.fasterxml.jackson.databind.JsonNode;
import ec.udla.fintech.consentimiento.aplicacion.ServicioConsentimientos;
import ec.udla.fintech.consentimiento.aplicacion.Usuario;
import ec.udla.fintech.consentimiento.dominio.AccionAuditoria;
import ec.udla.fintech.consentimiento.dominio.Alcance;
import ec.udla.fintech.consentimiento.dominio.BancoId;
import ec.udla.fintech.consentimiento.dominio.Finalidad;
import ec.udla.fintech.consentimiento.dominio.Rol;
import ec.udla.fintech.consentimiento.persistencia.Consentimiento;
import ec.udla.fintech.consentimiento.persistencia.EventoSaliente;
import ec.udla.fintech.consentimiento.persistencia.EventoSalienteRepositorio;
import ec.udla.fintech.consentimiento.persistencia.RegistroAuditoria;
import ec.udla.fintech.consentimiento.persistencia.RegistroAuditoriaRepositorio;
import ec.udla.fintech.consentimiento.soporte.Esperar;
import ec.udla.fintech.consentimiento.soporte.PruebaIntegracionBase;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Bandeja de salida, vencimiento programado y consumo de DatosEliminados con un RabbitMQ real. */
class EventosConsentimientoIntegracionTest extends PruebaIntegracionBase {

    private static final LocalDate HOY = LocalDate.now(ZoneId.of("America/Guayaquil"));

    @Autowired
    private ServicioConsentimientos servicio;

    @Autowired
    private EventoSalienteRepositorio bandeja;

    @Autowired
    private RegistroAuditoriaRepositorio auditoria;

    @Autowired
    private JdbcTemplate jdbc;

    private Consentimiento otorgar(UUID titular, BancoId banco, LocalDate hasta) {
        return servicio.otorgar(new Usuario(titular, Rol.CLIENTE), banco, Finalidad.CONSOLIDAR_SALDOS,
                Set.of(Alcance.SALDOS, Alcance.MOVIMIENTOS), hasta, true, null);
    }

    @Test
    void elEventoOtorgadoSalePorLaBandejaYQuedaMarcadoComoPublicado() {
        UUID titular = UUID.randomUUID();
        Consentimiento c = otorgar(titular, BancoId.BANCO_A, HOY.plusMonths(3));

        List<Message> eventos = recibirEventos(1500);

        assertThat(eventos).hasSize(1);
        JsonNode evento = cuerpo(eventos.getFirst());
        assertThat(evento.get("tipoEvento").asText()).isEqualTo("ConsentimientoOtorgado");
        assertThat(evento.get("consentimientoId").asText()).isEqualTo(c.getId().toString());
        assertThat(evento.get("alcance").toString()).isEqualTo("[\"SALDOS\",\"MOVIMIENTOS\"]");
        assertThat(evento.get("vigenteHasta").asText()).isEqualTo(HOY.plusMonths(3).toString());
        EventoSaliente guardado = bandeja.findById(UUID.fromString(evento.get("idEvento").asText())).orElseThrow();
        assertThat(guardado.getPublicadoEn()).isNotNull();
        assertThat(guardado.getIntentos()).isEqualTo(1);
    }

    @Test
    void siRabbitNoAceptaElEventoEsperaEnLaBandejaYSePublicaDespues() {
        Esperar.hasta(Duration.ofSeconds(5), () -> bandeja.countByPublicadoEnIsNull() == 0);
        admin.deleteExchange(ConfiguracionMensajeria.EXCHANGE_CONSENTIMIENTOS);
        UUID titular = UUID.randomUUID();
        try {
            otorgar(titular, BancoId.BANCO_B, HOY.plusMonths(1));

            // El cambio quedó guardado aunque el evento no pudo salir
            Esperar.hasta(Duration.ofSeconds(10), () -> jdbc.queryForObject(
                    "select count(*) from evento_saliente where publicado_en is null and intentos > 0", Integer.class) > 0);
            assertThat(servicio.listar(titular, null)).hasSize(1);
        } finally {
            // Vuelve el exchange (como cuando RabbitMQ se recupera) con todas sus colas y enlaces
            ((RabbitAdmin) admin).initialize();
            prepararColaDeNuevo();
        }

        Esperar.hasta(Duration.ofSeconds(10), () -> bandeja.countByPublicadoEnIsNull() == 0);
        List<Message> eventos = recibirEventos(1000);
        assertThat(eventos).hasSize(1);
        assertThat(cuerpo(eventos.getFirst()).get("titularId").asText()).isEqualTo(titular.toString());
    }

    private void prepararColaDeNuevo() {
        admin.declareBinding(org.springframework.amqp.core.BindingBuilder
                .bind(new org.springframework.amqp.core.Queue(COLA_EVENTOS, false))
                .to(new org.springframework.amqp.core.TopicExchange(ConfiguracionMensajeria.EXCHANGE_CONSENTIMIENTOS))
                .with("consentimiento.#"));
    }

    @Test
    void venceLosConsentimientosCuyaVigenciaTermino() {
        UUID titular = UUID.randomUUID();
        Consentimiento porVencer = otorgar(titular, BancoId.BANCO_C, HOY.plusDays(1));
        Consentimiento vigente = otorgar(titular, BancoId.BANCO_A, HOY.plusMonths(6));
        recibirEventos(1000);

        int vencidos = servicio.vencerVigentesAl(HOY.plusDays(2));

        assertThat(vencidos).isGreaterThanOrEqualTo(1);
        assertThat(servicio.obtener(titular, porVencer.getId()).getEstado().name()).isEqualTo("VENCIDO");
        assertThat(servicio.obtener(titular, vigente.getId()).getEstado().name()).isEqualTo("VIGENTE");
        List<Message> eventos = recibirEventos(1500).stream()
                .filter(m -> cuerpo(m).get("titularId").asText().equals(titular.toString())).toList();
        assertThat(eventos).hasSize(1);
        assertThat(eventos.getFirst().getMessageProperties().getReceivedRoutingKey()).isEqualTo("consentimiento.vencido");
        assertThat(cuerpo(eventos.getFirst()).get("motivo").asText()).isEqualTo("VIGENCIA_TERMINADA");
        assertThat(auditoria.findByTitularIdOrderByFechaAsc(titular))
                .anySatisfy(r -> {
                    assertThat(r.getActor()).isEqualTo("sistema");
                    assertThat(r.getAccion()).isEqualTo(AccionAuditoria.REVOCACION);
                });
        // Ejecutarlo otra vez no vuelve a vencer nada de este titular
        servicio.vencerVigentesAl(HOY.plusDays(2));
        assertThat(recibirEventos(1000)).isEmpty();
    }

    @Test
    void registraUnaSolaVezLaEliminacionQueConfirmaElServicioDeCuentas() {
        UUID titular = UUID.randomUUID();
        UUID idEvento = UUID.randomUUID();
        String evento = """
                {"idEvento":"%s","tipoEvento":"DatosEliminados","version":1,"ocurridoEn":"%s","titularId":"%s",
                 "bancoId":"BANCO_B","consentimientoId":"%s","cuentasEliminadas":1,"movimientosEliminados":8,
                 "soloMovimientos":false}
                """.formatted(idEvento, Instant.now(), titular, UUID.randomUUID());
        for (int i = 0; i < 2; i++) {
            MessageProperties propiedades = new MessageProperties();
            propiedades.setContentType(MessageProperties.CONTENT_TYPE_JSON);
            propiedades.setMessageId(idEvento.toString());
            rabbit.send(ConfiguracionMensajeria.EXCHANGE_CONSENTIMIENTOS, ConfiguracionMensajeria.CLAVE_DATOS_ELIMINADOS,
                    new Message(evento.getBytes(StandardCharsets.UTF_8), propiedades));
        }

        Esperar.hasta(Duration.ofSeconds(5), () -> auditoria.existsById(idEvento));
        Esperar.hasta(Duration.ofSeconds(3), () -> rabbit.execute(canal ->
                canal.queueDeclarePassive(ConfiguracionMensajeria.COLA_DATOS_ELIMINADOS).getMessageCount()) == 0);
        List<RegistroAuditoria> registros = auditoria.findByTitularIdOrderByFechaAsc(titular);
        assertThat(registros).hasSize(1);
        assertThat(registros.getFirst().getActor()).isEqualTo("servicio-cuentas");
        assertThat(registros.getFirst().getAccion()).isEqualTo(AccionAuditoria.ELIMINACION);
        assertThat(registros.getFirst().getRecurso()).isEqualTo("cuentas/BANCO_B");
        assertThat(registros.getFirst().getDetalle()).isEqualTo("Eliminados: 1 cuenta y 8 movimientos");
    }

    @Test
    void unEventoIncompletoTerminaEnLaColaDeFallidos() {
        rabbit.execute(canal -> canal.queuePurge(ConfiguracionMensajeria.COLA_DATOS_ELIMINADOS + ".dlq"));
        MessageProperties propiedades = new MessageProperties();
        propiedades.setContentType(MessageProperties.CONTENT_TYPE_JSON);
        rabbit.send(ConfiguracionMensajeria.EXCHANGE_CONSENTIMIENTOS, ConfiguracionMensajeria.CLAVE_DATOS_ELIMINADOS,
                new Message("{\"tipoEvento\":\"DatosEliminados\"}".getBytes(StandardCharsets.UTF_8), propiedades));

        Message fallido = rabbit.receive(ConfiguracionMensajeria.COLA_DATOS_ELIMINADOS + ".dlq", 10000);

        assertThat(fallido).isNotNull();
    }

    @Test
    void laAuditoriaNoSePuedeModificarNiBorrar() {
        UUID titular = UUID.randomUUID();
        otorgar(titular, BancoId.BANCO_A, HOY.plusMonths(1));

        assertThatThrownBy(() -> jdbc.update("update registro_auditoria set actor = 'otro' where titular_id = ?", titular))
                .hasMessageContaining("solo inserción");
        assertThatThrownBy(() -> jdbc.update("delete from registro_auditoria where titular_id = ?", titular))
                .hasMessageContaining("solo inserción");
    }
}
