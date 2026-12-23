package ec.udla.fintech.gateway.seguridad;

import org.springframework.boot.autoconfigure.security.oauth2.resource.OAuth2ResourceServerProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.AuthenticationServiceException;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.JwtClaimNames;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusReactiveJwtDecoder;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;

import java.time.Duration;
import java.util.Collection;
import java.util.Collections;
import java.util.concurrent.TimeoutException;

/**
 * Valida el token sin llamar a Keycloak en cada petición: las claves públicas se piden una vez y quedan en memoria. Se
 * revisan la firma, la vigencia, el emisor y que el token sea para esta API (audiencia).
 */
@Configuration
public class ConfiguracionToken {

    @Bean
    ReactiveJwtDecoder validadorToken(OAuth2ResourceServerProperties propiedades) {
        OAuth2ResourceServerProperties.Jwt jwt = propiedades.getJwt();
        NimbusReactiveJwtDecoder decodificador = NimbusReactiveJwtDecoder.withJwkSetUri(jwt.getJwkSetUri()).build();
        decodificador.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                JwtValidators.createDefaultWithIssuer(jwt.getIssuerUri()),
                new JwtClaimValidator<Collection<String>>(JwtClaimNames.AUD,
                        audiencia -> audiencia != null && !Collections.disjoint(audiencia, jwt.getAudiences()))));
        // Si Keycloak no entrega las claves, el token no es inválido: falta el servicio y se responde 503
        return token -> decodificador.decode(token)
                .timeout(Duration.ofSeconds(5))
                .onErrorMap(e -> e instanceof IllegalStateException || e instanceof TimeoutException,
                        e -> new AuthenticationServiceException("No se obtuvieron las claves de Keycloak", e));
    }
}
