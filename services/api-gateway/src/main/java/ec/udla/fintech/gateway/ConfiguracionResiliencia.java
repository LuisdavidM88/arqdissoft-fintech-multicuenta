package ec.udla.fintech.gateway;

import io.github.resilience4j.bulkhead.BulkheadConfig;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.timelimiter.TimeLimiterConfig;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.circuitbreaker.resilience4j.ReactiveResilience4JCircuitBreakerFactory;
import org.springframework.cloud.circuitbreaker.resilience4j.ReactiveResilience4jBulkheadProvider;
import org.springframework.cloud.circuitbreaker.resilience4j.Resilience4JConfigBuilder;
import org.springframework.cloud.circuitbreaker.resilience4j.Resilience4jBulkheadConfigurationBuilder;
import org.springframework.cloud.client.circuitbreaker.Customizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

/**
 * Circuit Breaker y Bulkhead por microservicio: si uno falla o se pone lento, el gateway responde enseguida y los demás
 * siguen funcionando.
 */
@Configuration
public class ConfiguracionResiliencia {

    @Bean
    Customizer<ReactiveResilience4JCircuitBreakerFactory> circuitos(
            @Value("${gateway.circuito.espera-abierto:10s}") Duration esperaAbierto,
            @Value("${gateway.circuito.tiempo-maximo:25s}") Duration tiempoMaximo) {
        return fabrica -> fabrica.configureDefault(id -> new Resilience4JConfigBuilder(id)
                .circuitBreakerConfig(CircuitBreakerConfig.custom()
                        .slidingWindowSize(20)
                        .minimumNumberOfCalls(10)
                        .failureRateThreshold(50)
                        .waitDurationInOpenState(esperaAbierto)
                        .permittedNumberOfCallsInHalfOpenState(3)
                        .build())
                .timeLimiterConfig(TimeLimiterConfig.custom().timeoutDuration(tiempoMaximo).build())
                .build());
    }

    /**
     * Cuántas peticiones a la vez puede tener cada servicio en una réplica del gateway. Son las que atiende un servicio al
     * mismo tiempo (200 hilos): con el valor de la biblioteca (25) se rechazaban consultas con los servicios sanos.
     */
    @Bean
    Customizer<ReactiveResilience4jBulkheadProvider> concurrencia(
            @Value("${gateway.circuito.concurrencia-maxima:200}") int maxima) {
        return proveedor -> proveedor.configureDefault(id -> new Resilience4jBulkheadConfigurationBuilder()
                .bulkheadConfig(BulkheadConfig.custom().maxConcurrentCalls(maxima).build())
                .build());
    }
}
