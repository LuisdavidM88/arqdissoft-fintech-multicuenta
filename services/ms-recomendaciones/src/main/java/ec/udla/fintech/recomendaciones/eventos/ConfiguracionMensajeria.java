package ec.udla.fintech.recomendaciones.eventos;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarables;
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
 * Colas propias del servicio de recomendaciones; las declaraciones son idénticas a infra/rabbitmq/definitions.json.
 * <ul>
 *   <li>recomendaciones.movimiento-nuevo ← fm.movimientos (movimiento.nuevo)</li>
 *   <li>recomendaciones.consentimiento-otorgado ← fm.consentimientos (consentimiento.otorgado)</li>
 *   <li>recomendaciones.consentimiento-revocado ← fm.consentimientos (consentimiento.revocado y consentimiento.vencido)</li>
 *   <li>recomendaciones.datos-eliminados ← fm.consentimientos (datos.eliminados)</li>
 * </ul>
 * Cada una tiene su .dlq en fm.dlx para los mensajes que fallan cinco veces.
 */
@Configuration
public class ConfiguracionMensajeria {

    public static final String EXCHANGE_MOVIMIENTOS = "fm.movimientos";
    public static final String EXCHANGE_CONSENTIMIENTOS = "fm.consentimientos";
    public static final String EXCHANGE_DLX = "fm.dlx";
    public static final String COLA_MOVIMIENTO_NUEVO = "recomendaciones.movimiento-nuevo";
    public static final String COLA_CONSENTIMIENTO_OTORGADO = "recomendaciones.consentimiento-otorgado";
    public static final String COLA_CONSENTIMIENTO_REVOCADO = "recomendaciones.consentimiento-revocado";
    public static final String COLA_DATOS_ELIMINADOS = "recomendaciones.datos-eliminados";

    @Bean
    Declarables topologia() {
        TopicExchange movimientos = ExchangeBuilder.topicExchange(EXCHANGE_MOVIMIENTOS).durable(true).build();
        TopicExchange consentimientos = ExchangeBuilder.topicExchange(EXCHANGE_CONSENTIMIENTOS).durable(true).build();
        TopicExchange fallidos = ExchangeBuilder.topicExchange(EXCHANGE_DLX).durable(true).build();
        Queue movimientoNuevo = colaConFallidos(COLA_MOVIMIENTO_NUEVO);
        Queue otorgado = colaConFallidos(COLA_CONSENTIMIENTO_OTORGADO);
        Queue revocado = colaConFallidos(COLA_CONSENTIMIENTO_REVOCADO);
        Queue eliminados = colaConFallidos(COLA_DATOS_ELIMINADOS);
        Queue dlqMovimiento = colaDeFallidos(COLA_MOVIMIENTO_NUEVO);
        Queue dlqOtorgado = colaDeFallidos(COLA_CONSENTIMIENTO_OTORGADO);
        Queue dlqRevocado = colaDeFallidos(COLA_CONSENTIMIENTO_REVOCADO);
        Queue dlqEliminados = colaDeFallidos(COLA_DATOS_ELIMINADOS);
        return new Declarables(movimientos, consentimientos, fallidos,
                movimientoNuevo, otorgado, revocado, eliminados, dlqMovimiento, dlqOtorgado, dlqRevocado, dlqEliminados,
                enlace(movimientoNuevo, movimientos, "movimiento.nuevo"),
                enlace(otorgado, consentimientos, "consentimiento.otorgado"),
                enlace(revocado, consentimientos, "consentimiento.revocado"),
                enlace(revocado, consentimientos, "consentimiento.vencido"),
                enlace(eliminados, consentimientos, "datos.eliminados"),
                enlace(dlqMovimiento, fallidos, COLA_MOVIMIENTO_NUEVO),
                enlace(dlqOtorgado, fallidos, COLA_CONSENTIMIENTO_OTORGADO),
                enlace(dlqRevocado, fallidos, COLA_CONSENTIMIENTO_REVOCADO),
                enlace(dlqEliminados, fallidos, COLA_DATOS_ELIMINADOS));
    }

    private static Binding enlace(Queue cola, TopicExchange exchange, String clave) {
        return BindingBuilder.bind(cola).to(exchange).with(clave);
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
