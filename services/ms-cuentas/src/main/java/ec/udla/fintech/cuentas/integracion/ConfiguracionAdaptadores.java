package ec.udla.fintech.cuentas.integracion;

import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.retry.RetryRegistry;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

/**
 * Registra el selector (Strategy) con cada adaptador ya decorado con su Circuit Breaker y su reintento.
 * La configuración de ambos está en application.yml (resilience4j.*).
 */
@Configuration
public class ConfiguracionAdaptadores {

    @Bean
    SelectorAdaptadorBanco selectorAdaptadorBanco(List<AdaptadorBanco> adaptadores,
                                                  CircuitBreakerRegistry circuitos,
                                                  RetryRegistry reintentos) {
        return new SelectorAdaptadorBanco(adaptadores.stream()
                .map(adaptador -> {
                    String nombre = AdaptadorBancoResiliente.nombreInstancia(adaptador.banco());
                    return (AdaptadorBanco) new AdaptadorBancoResiliente(adaptador,
                            circuitos.circuitBreaker(nombre), reintentos.retry(nombre));
                })
                .toList());
    }
}
