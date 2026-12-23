package ec.udla.fintech.gateway.filtros;

import org.springframework.cloud.gateway.filter.ratelimit.RedisRateLimiter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class ConfiguracionLimite {

    /** El conteo vive en Redis, así que el límite es el mismo aunque haya varias réplicas del gateway. */
    @Bean
    RedisRateLimiter limitador(PropiedadesLimite limites) {
        RedisRateLimiter limitador = new RedisRateLimiter(limites.general().porSegundo(), limites.general().rafaga());
        limitador.getConfig().put(LimitePeticionesFiltro.GENERAL, cubo(limites.general()));
        limitador.getConfig().put(LimitePeticionesFiltro.SINCRONIZACION, cubo(limites.sincronizacion()));
        limitador.getConfig().put(LimitePeticionesFiltro.INICIO_DE_SESION, cubo(limites.inicioDeSesion()));
        return limitador;
    }

    private static RedisRateLimiter.Config cubo(PropiedadesLimite.Cubo limite) {
        return new RedisRateLimiter.Config().setReplenishRate(limite.porSegundo()).setBurstCapacity(limite.rafaga())
                .setRequestedTokens(1);
    }
}
