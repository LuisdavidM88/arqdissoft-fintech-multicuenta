package ec.udla.fintech.consentimiento.eventos;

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
 * El servicio de consentimiento publica en fm.consentimientos (otorgado, revocado, vencido) y consume
 * datos.eliminados, que envía el servicio de cuentas cuando termina de borrar. Las declaraciones son idénticas
 * a infra/rabbitmq/definitions.json, así que repetirlas no cambia nada.
 */
@Configuration
public class ConfiguracionMensajeria {

    public static final String EXCHANGE_CONSENTIMIENTOS = "fm.consentimientos";
    public static final String EXCHANGE_DLX = "fm.dlx";
    public static final String CLAVE_DATOS_ELIMINADOS = "datos.eliminados";
    public static final String COLA_DATOS_ELIMINADOS = "consentimiento.datos-eliminados";

    @Bean
    TopicExchange exchangeConsentimientos() {
        return ExchangeBuilder.topicExchange(EXCHANGE_CONSENTIMIENTOS).durable(true).build();
    }

    @Bean
    TopicExchange exchangeMensajesFallidos() {
        return ExchangeBuilder.topicExchange(EXCHANGE_DLX).durable(true).build();
    }

    @Bean
    Queue colaDatosEliminados() {
        return QueueBuilder.durable(COLA_DATOS_ELIMINADOS).quorum().deliveryLimit(5)
                .deadLetterExchange(EXCHANGE_DLX).deadLetterRoutingKey(COLA_DATOS_ELIMINADOS).build();
    }

    @Bean
    Queue colaDatosEliminadosFallidos() {
        return QueueBuilder.durable(COLA_DATOS_ELIMINADOS + ".dlq").withArgument("x-queue-type", "classic").build();
    }

    @Bean
    Binding enlaceDatosEliminados() {
        return BindingBuilder.bind(colaDatosEliminados()).to(exchangeConsentimientos()).with(CLAVE_DATOS_ELIMINADOS);
    }

    @Bean
    Binding enlaceDatosEliminadosFallidos() {
        return BindingBuilder.bind(colaDatosEliminadosFallidos()).to(exchangeMensajesFallidos())
                .with(COLA_DATOS_ELIMINADOS);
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
