package ec.udla.fintech.recomendaciones.soporte;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import ec.udla.fintech.recomendaciones.eventos.ConfiguracionMensajeria;
import ec.udla.fintech.recomendaciones.persistencia.RecalculoPendienteRepositorio;
import org.springframework.amqp.core.AmqpAdmin;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.core.QueueInformation;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.containers.RabbitMQContainer;
import org.testcontainers.lifecycle.Startables;

/** Base de las pruebas de integración: PostgreSQL 17, Redis 7.4 y RabbitMQ 4.1 reales con Testcontainers. */
@SpringBootTest
@AutoConfigureMockMvc
public abstract class PruebaIntegracionBase {

    protected static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17-alpine");
    protected static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7.4-alpine")
            .withCommand("redis-server", "--requirepass", "redis_dev")
            .withExposedPorts(6379);
    protected static final RabbitMQContainer RABBITMQ = new RabbitMQContainer("rabbitmq:4.1-management-alpine");

    static {
        Startables.deepStart(POSTGRES, REDIS, RABBITMQ).join();
    }

    @DynamicPropertySource
    static void propiedades(DynamicPropertyRegistry registro) {
        registro.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registro.add("spring.datasource.username", POSTGRES::getUsername);
        registro.add("spring.datasource.password", POSTGRES::getPassword);
        registro.add("spring.data.redis.host", REDIS::getHost);
        registro.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
        registro.add("spring.data.redis.password", () -> "redis_dev");
        registro.add("spring.rabbitmq.host", RABBITMQ::getHost);
        registro.add("spring.rabbitmq.port", RABBITMQ::getAmqpPort);
        registro.add("spring.rabbitmq.username", () -> "guest");
        registro.add("spring.rabbitmq.password", RABBITMQ::getAdminPassword);
        registro.add("spring.rabbitmq.listener.simple.retry.initial-interval", () -> "100ms");
        registro.add("recomendaciones.recalculo.intervalo-ms", () -> "200");
    }

    @Autowired
    protected MockMvc mvc;

    @Autowired
    protected RabbitTemplate rabbit;

    @Autowired
    private RecalculoPendienteRepositorio pendientes;

    @Autowired
    private AmqpAdmin admin;

    private static final List<String> COLAS = List.of(ConfiguracionMensajeria.COLA_MOVIMIENTO_NUEVO,
            ConfiguracionMensajeria.COLA_CONSENTIMIENTO_OTORGADO, ConfiguracionMensajeria.COLA_CONSENTIMIENTO_REVOCADO,
            ConfiguracionMensajeria.COLA_DATOS_ELIMINADOS);

    /**
     * Espera a que los consumidores vacíen las colas y el recálculo procese a todos los titulares marcados. Exige que
     * siga así un segundo: un mensaje ya entregado al consumidor no cuenta en la cola, pero aún puede marcar titulares.
     */
    protected void esperarRecalculo() {
        long[] tranquiloDesde = {0};
        Esperar.hasta(Duration.ofSeconds(30), () -> {
            boolean quedaTrabajo = pendientes.contar() > 0 || COLAS.stream().anyMatch(this::tieneMensajes);
            if (quedaTrabajo) {
                tranquiloDesde[0] = 0;
                return false;
            }
            if (tranquiloDesde[0] == 0) {
                tranquiloDesde[0] = System.nanoTime();
            }
            return System.nanoTime() - tranquiloDesde[0] >= Duration.ofSeconds(1).toNanos();
        });
    }

    private boolean tieneMensajes(String cola) {
        QueueInformation informacion = admin.getQueueInfo(cola);
        return informacion != null && informacion.getMessageCount() > 0;
    }

    protected void movimiento(UUID titular, String banco, String tipo, String fecha, String monto, String descripcion) {
        movimiento(UUID.randomUUID(), UUID.randomUUID(), titular, banco, tipo, fecha, monto, descripcion);
    }

    /** MovimientoNuevo como lo publica el servicio de cuentas. */
    protected void movimiento(UUID idEvento, UUID movimientoId, UUID titular, String banco, String tipo, String fecha,
                              String monto, String descripcion) {
        publicar(ConfiguracionMensajeria.EXCHANGE_MOVIMIENTOS, "movimiento.nuevo", """
                {"idEvento":"%s","tipoEvento":"MovimientoNuevo","version":1,"ocurridoEn":"%s","titularId":"%s",
                 "cuentaId":"%s","bancoId":"%s","movimientoId":"%s","idExterno":"X","fecha":"%s","tipo":"%s",
                 "monto":%s,"moneda":"USD","descripcion":"%s","comercio":null,
                 "contexto":{"cantidadDebitos30Dias":3,"promedioDebito30Dias":28.16}}
                """.formatted(idEvento, Instant.now(), titular, UUID.randomUUID(), banco, movimientoId, fecha, tipo,
                monto, descripcion));
    }

    protected void consentimiento(String tipoEvento, UUID consentimientoId, UUID titular, String banco,
                                  String finalidad) {
        String clave = switch (tipoEvento) {
            case "ConsentimientoOtorgado" -> "consentimiento.otorgado";
            case "ConsentimientoVencido" -> "consentimiento.vencido";
            default -> "consentimiento.revocado";
        };
        publicar(ConfiguracionMensajeria.EXCHANGE_CONSENTIMIENTOS, clave, """
                {"idEvento":"%s","tipoEvento":"%s","version":1,"ocurridoEn":"%s","consentimientoId":"%s",
                 "titularId":"%s","bancoId":"%s","finalidad":"%s","alcance":["SALDOS","MOVIMIENTOS"],
                 "estado":"VIGENTE","vigenteHasta":"2099-12-31","motivo":null}
                """.formatted(UUID.randomUUID(), tipoEvento, Instant.now(), consentimientoId, titular, banco,
                finalidad));
    }

    protected void datosEliminados(UUID titular, String banco) {
        publicar(ConfiguracionMensajeria.EXCHANGE_CONSENTIMIENTOS, "datos.eliminados", """
                {"idEvento":"%s","tipoEvento":"DatosEliminados","version":1,"ocurridoEn":"%s","titularId":"%s",
                 "bancoId":"%s","consentimientoId":"%s","cuentasEliminadas":1,"movimientosEliminados":7,
                 "soloMovimientos":false}
                """.formatted(UUID.randomUUID(), Instant.now(), titular, banco, UUID.randomUUID()));
    }

    /** Los movimientos de diciembre de los tres bancos simulados, como llegan del servicio de cuentas. */
    protected void movimientosDeLosBancosSimulados(UUID t) {
        movimiento(t, "BANCO_A", "CREDITO", "2026-12-01T14:05:00Z", "1450.00", "ACREDITACION NOMINA");
        movimiento(t, "BANCO_A", "DEBITO", "2026-12-02T23:22:00Z", "86.45", "SUPERMAXI EL BOSQUE");
        movimiento(t, "BANCO_A", "DEBITO", "2026-12-03T12:10:00Z", "10.99", "NETFLIX.COM");
        movimiento(t, "BANCO_A", "DEBITO", "2026-12-06T02:40:00Z", "7.80", "UBER TRIP");
        movimiento(t, "BANCO_A", "DEBITO", "2026-12-07T13:15:00Z", "25.00", "PRIMAX GASOLINERA");
        movimiento(t, "BANCO_A", "DEBITO", "2026-12-09T17:00:00Z", "5.99", "SPOTIFY P1A2B3");
        movimiento(t, "BANCO_A", "DEBITO", "2026-12-11T00:31:00Z", "18.60", "FYBECA CCI");
        movimiento(t, "BANCO_A", "DEBITO", "2026-12-12T16:47:00Z", "42.30", "KYWI CUMBAYA");
        movimiento(t, "BANCO_A", "DEBITO", "2026-12-14T07:17:00Z", "1850.00", "TECNO IMPORT ONLINE");
        movimiento(t, "BANCO_A", "DEBITO", "2026-12-15T22:05:00Z", "73.10", "SUPERMAXI EL BOSQUE");
        movimiento(t, "BANCO_B", "DEBITO", "2026-12-01T15:12:00Z", "32.48", "PAGO CNT INTERNET FIJO");
        movimiento(t, "BANCO_B", "DEBITO", "2026-12-03T12:11:00Z", "10.99", "NETFLIX.COM SUSCRIPCION");
        movimiento(t, "BANCO_B", "DEBITO", "2026-12-04T20:40:00Z", "28.75", "EMPRESA ELECTRICA QUITO");
        movimiento(t, "BANCO_B", "CREDITO", "2026-12-06T14:00:00Z", "200.00", "TRANSFERENCIA RECIBIDA");
        movimiento(t, "BANCO_B", "DEBITO", "2026-12-09T00:55:00Z", "112.40", "MEGAMAXI SCALA");
        movimiento(t, "BANCO_B", "DEBITO", "2026-12-12T01:02:00Z", "8.99", "DISNEY PLUS");
        movimiento(t, "BANCO_B", "DEBITO", "2026-12-13T18:30:00Z", "60.00", "RETIRO CAJERO AUTOMATICO");
        movimiento(t, "BANCO_B", "DEBITO", "2026-12-16T02:18:00Z", "14.50", "KFC QUICENTRO");
        movimiento(t, "BANCO_C", "DEBITO", "2026-12-02T05:00:00Z", "12.40", "FARMACIAS CRUZ AZUL");
        movimiento(t, "BANCO_C", "DEBITO", "2026-12-05T05:00:00Z", "5.99", "SPOTIFY PREMIUM");
        movimiento(t, "BANCO_C", "CREDITO", "2026-12-07T05:00:00Z", "150.00", "DEPOSITO EN EFECTIVO");
        movimiento(t, "BANCO_C", "DEBITO", "2026-12-09T05:00:00Z", "300.00", "PAGO TARJETA DE CREDITO");
        movimiento(t, "BANCO_C", "DEBITO", "2026-12-12T05:00:00Z", "9.50", "CINEMARK QUICENTRO");
        movimiento(t, "BANCO_C", "DEBITO", "2026-12-14T05:00:00Z", "35.00", "GIMNASIO BODY FIT");
        movimiento(t, "BANCO_C", "DEBITO", "2026-12-16T05:00:00Z", "54.20", "SUPERMAXI LA Y");
    }

    private void publicar(String exchange, String clave, String cuerpo) {
        MessageProperties propiedades = new MessageProperties();
        propiedades.setContentType(MessageProperties.CONTENT_TYPE_JSON);
        rabbit.send(exchange, clave, new Message(cuerpo.getBytes(StandardCharsets.UTF_8), propiedades));
    }
}
