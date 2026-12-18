package ec.udla.fintech.alertas.eventos;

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
 * Consume MovimientoInusual (fm.alertas), y DatosEliminados y los eventos de consentimiento (fm.consentimientos) con
 * sus propias colas, y publica AlertaCreada en fm.alertas. Las declaraciones son idénticas a infra/rabbitmq/definitions.json.
 */
@Configuration
public class ConfiguracionMensajeria {

    public static final String EXCHANGE_ALERTAS = "fm.alertas";
    public static final String EXCHANGE_CONSENTIMIENTOS = "fm.consentimientos";
    public static final String EXCHANGE_DLX = "fm.dlx";
    public static final String COLA_MOVIMIENTO_INUSUAL = "alertas.movimiento-inusual";
    public static final String COLA_DATOS_ELIMINADOS = "alertas.datos-eliminados";
    public static final String COLA_CONSENTIMIENTO_OTORGADO = "alertas.consentimiento-otorgado";
    public static final String COLA_CONSENTIMIENTO_REVOCADO = "alertas.consentimiento-revocado";

    @Bean
    TopicExchange exchangeAlertas() {
        return ExchangeBuilder.topicExchange(EXCHANGE_ALERTAS).durable(true).build();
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
    Queue colaMovimientoInusual() {
        return colaConFallidos(COLA_MOVIMIENTO_INUSUAL);
    }

    @Bean
    Queue colaMovimientoInusualFallidos() {
        return colaDeFallidos(COLA_MOVIMIENTO_INUSUAL);
    }

    @Bean
    Queue colaDatosEliminados() {
        return colaConFallidos(COLA_DATOS_ELIMINADOS);
    }

    @Bean
    Queue colaDatosEliminadosFallidos() {
        return colaDeFallidos(COLA_DATOS_ELIMINADOS);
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
    Binding enlaceConsentimientoOtorgado() {
        return BindingBuilder.bind(colaConsentimientoOtorgado()).to(exchangeConsentimientos())
                .with("consentimiento.otorgado");
    }

    @Bean
    Binding enlaceConsentimientoRevocado() {
        return BindingBuilder.bind(colaConsentimientoRevocado()).to(exchangeConsentimientos())
                .with("consentimiento.revocado");
    }

    @Bean
    Binding enlaceConsentimientoVencido() {
        return BindingBuilder.bind(colaConsentimientoRevocado()).to(exchangeConsentimientos())
                .with("consentimiento.vencido");
    }

    @Bean
    Binding enlaceConsentimientoOtorgadoFallidos() {
        return BindingBuilder.bind(colaConsentimientoOtorgadoFallidos()).to(exchangeMensajesFallidos())
                .with(COLA_CONSENTIMIENTO_OTORGADO);
    }

    @Bean
    Binding enlaceConsentimientoRevocadoFallidos() {
        return BindingBuilder.bind(colaConsentimientoRevocadoFallidos()).to(exchangeMensajesFallidos())
                .with(COLA_CONSENTIMIENTO_REVOCADO);
    }

    @Bean
    Binding enlaceMovimientoInusual() {
        return BindingBuilder.bind(colaMovimientoInusual()).to(exchangeAlertas()).with("movimiento.inusual");
    }

    @Bean
    Binding enlaceDatosEliminados() {
        return BindingBuilder.bind(colaDatosEliminados()).to(exchangeConsentimientos()).with("datos.eliminados");
    }

    @Bean
    Binding enlaceMovimientoInusualFallidos() {
        return BindingBuilder.bind(colaMovimientoInusualFallidos()).to(exchangeMensajesFallidos())
                .with(COLA_MOVIMIENTO_INUSUAL);
    }

    @Bean
    Binding enlaceDatosEliminadosFallidos() {
        return BindingBuilder.bind(colaDatosEliminadosFallidos()).to(exchangeMensajesFallidos())
                .with(COLA_DATOS_ELIMINADOS);
    }

    private static Queue colaConFallidos(String nombre) {
        return QueueBuilder.durable(nombre).quorum().deliveryLimit(5)
                .deadLetterExchange(EXCHANGE_DLX).deadLetterRoutingKey(nombre).build();
    }

    private static Queue colaDeFallidos(String nombre) {
        return QueueBuilder.durable(nombre + ".dlq").withArgument("x-queue-type", "classic").build();
    }

    @Bean
    RabbitAdmin rabbitAdmin(ConnectionFactory conexiones) {
        RabbitAdmin admin = new RabbitAdmin(conexiones);
        admin.setIgnoreDeclarationExceptions(true);
        return admin;
    }

    @Bean
    MessageConverter conversorJson(ObjectMapper objectMapper) {
        Jackson2JsonMessageConverter conversor = new Jackson2JsonMessageConverter(objectMapper);
        conversor.setAlwaysConvertToInferredType(true);
        return conversor;
    }
}
