package ec.udla.fintech.cuentas.eventos;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.ExchangeBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * El servicio de cuentas publica en fm.movimientos (MovimientoNuevo) y en fm.consentimientos (DatosEliminados), y
 * consume los eventos de consentimiento con sus propias colas. Todo se declara igual que en
 * infra/rabbitmq/definitions.json, así que repetir la declaración no cambia nada.
 */
@Configuration
public class ConfiguracionMensajeria {

    public static final String EXCHANGE_MOVIMIENTOS = "fm.movimientos";
    public static final String CLAVE_MOVIMIENTO_NUEVO = "movimiento.nuevo";

    public static final String EXCHANGE_CONSENTIMIENTOS = "fm.consentimientos";
    public static final String EXCHANGE_DLX = "fm.dlx";
    public static final String CLAVE_DATOS_ELIMINADOS = "datos.eliminados";
    public static final String COLA_CONSENTIMIENTO_OTORGADO = "cuentas.consentimiento-otorgado";
    /** Recibe los revocados y los vencidos: en ambos casos termina la autorización y se borran datos. */
    public static final String COLA_CONSENTIMIENTO_REVOCADO = "cuentas.consentimiento-revocado";

    @Bean
    TopicExchange exchangeMovimientos() {
        return ExchangeBuilder.topicExchange(EXCHANGE_MOVIMIENTOS).durable(true).build();
    }

    @Bean
    TopicExchange exchangeConsentimientos() {
        return ExchangeBuilder.topicExchange(EXCHANGE_CONSENTIMIENTOS).durable(true).build();
    }

    @Bean
    TopicExchange exchangeMensajesFallidos() {
        return ExchangeBuilder.topicExchange(EXCHANGE_DLX).durable(true).build();
    }

    @Bean
    Queue colaConsentimientoOtorgado() {
        return colaConFallidos(COLA_CONSENTIMIENTO_OTORGADO);
    }

    @Bean
    Queue colaConsentimientoOtorgadoFallidos() {
        return colaDeFallidos(COLA_CONSENTIMIENTO_OTORGADO);
    }

    @Bean
    Queue colaConsentimientoRevocado() {
        return colaConFallidos(COLA_CONSENTIMIENTO_REVOCADO);
    }

    @Bean
    Queue colaConsentimientoRevocadoFallidos() {
        return colaDeFallidos(COLA_CONSENTIMIENTO_REVOCADO);
    }

    @Bean
    Binding enlaceOtorgado() {
        return BindingBuilder.bind(colaConsentimientoOtorgado()).to(exchangeConsentimientos())
                .with("consentimiento.otorgado");
    }

    @Bean
    Binding enlaceRevocado() {
        return BindingBuilder.bind(colaConsentimientoRevocado()).to(exchangeConsentimientos())
                .with("consentimiento.revocado");
    }

    @Bean
    Binding enlaceVencido() {
        return BindingBuilder.bind(colaConsentimientoRevocado()).to(exchangeConsentimientos())
                .with("consentimiento.vencido");
    }

    @Bean
    Binding enlaceOtorgadoFallidos() {
        return BindingBuilder.bind(colaConsentimientoOtorgadoFallidos()).to(exchangeMensajesFallidos())
                .with(COLA_CONSENTIMIENTO_OTORGADO);
    }

    @Bean
    Binding enlaceRevocadoFallidos() {
        return BindingBuilder.bind(colaConsentimientoRevocadoFallidos()).to(exchangeMensajesFallidos())
                .with(COLA_CONSENTIMIENTO_REVOCADO);
    }

    /** Cola quorum: después de 5 entregas fallidas el mensaje pasa a fm.dlx y de ahí a su .dlq. */
    private static Queue colaConFallidos(String nombre) {
        return QueueBuilder.durable(nombre).quorum().deliveryLimit(5)
                .deadLetterExchange(EXCHANGE_DLX).deadLetterRoutingKey(nombre).build();
    }

    private static Queue colaDeFallidos(String nombre) {
        return QueueBuilder.durable(nombre + ".dlq").withArgument("x-queue-type", "classic").build();
    }

    /** Si una cola ya existe con otros argumentos, se registra la diferencia y el servicio arranca igual. */
    @Bean
    RabbitAdmin rabbitAdmin(ConnectionFactory conexiones) {
        RabbitAdmin admin = new RabbitAdmin(conexiones);
        admin.setIgnoreDeclarationExceptions(true);
        return admin;
    }

    /** El tipo del mensaje se toma del parámetro del consumidor, no de la clase Java del publicador. */
    @Bean
    MessageConverter conversorJson(ObjectMapper objectMapper) {
        Jackson2JsonMessageConverter conversor = new Jackson2JsonMessageConverter(objectMapper);
        conversor.setAlwaysConvertToInferredType(true);
        return conversor;
    }
}
