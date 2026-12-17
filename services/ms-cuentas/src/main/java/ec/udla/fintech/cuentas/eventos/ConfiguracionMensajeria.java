package ec.udla.fintech.cuentas.eventos;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.amqp.core.ExchangeBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * El servicio de cuentas es el publicador de fm.movimientos: declara el exchange (idéntico al de
 * infra/rabbitmq/definitions.json, así la declaración es idempotente). Las colas son de los consumidores.
 */
@Configuration
public class ConfiguracionMensajeria {

    public static final String EXCHANGE_MOVIMIENTOS = "fm.movimientos";
    public static final String CLAVE_MOVIMIENTO_NUEVO = "movimiento.nuevo";

    @Bean
    TopicExchange exchangeMovimientos() {
        return ExchangeBuilder.topicExchange(EXCHANGE_MOVIMIENTOS).durable(true).build();
    }

    @Bean
    MessageConverter conversorJson(ObjectMapper objectMapper) {
        return new Jackson2JsonMessageConverter(objectMapper);
    }
}
