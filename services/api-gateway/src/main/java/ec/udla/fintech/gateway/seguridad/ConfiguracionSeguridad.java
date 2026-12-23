package ec.udla.fintech.gateway.seguridad;

import ec.udla.fintech.gateway.errores.EscritorErrores;
import org.springframework.boot.actuate.autoconfigure.security.reactive.EndpointRequest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.authorization.ReactiveAuthorizationManager;
import org.springframework.security.config.annotation.web.reactive.EnableWebFluxSecurity;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.ReactiveJwtAuthenticationConverterAdapter;
import org.springframework.security.web.server.SecurityWebFilterChain;
import org.springframework.security.web.server.ServerAuthenticationEntryPoint;
import org.springframework.security.web.server.authorization.AuthorizationContext;
import org.springframework.security.web.server.authorization.ServerAccessDeniedHandler;
import org.springframework.security.web.server.context.NoOpServerSecurityContextRepository;
import org.springframework.security.web.server.util.matcher.ServerWebExchangeMatchers;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.reactive.CorsConfigurationSource;
import org.springframework.web.cors.reactive.UrlBasedCorsConfigurationSource;

import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Quién puede llamar a cada ruta. El token se valida con las claves públicas de Keycloak (firma, emisor, audiencia y
 * vigencia); no se guarda sesión en el gateway, así que cualquier réplica atiende cualquier petición.
 */
@Configuration
@EnableWebFluxSecurity
public class ConfiguracionSeguridad {

    static final String ROL_CLIENTE = "ROLE_cliente";
    static final String ROL_SOPORTE = "ROLE_soporte";
    private static final String SCOPE_CUENTAS = "SCOPE_cuentas";
    private static final String SCOPE_TITULAR = "SCOPE_titular";

    /**
     * Salud y métricas, para Docker y Prometheus. Solo aplica al puerto de administración (9080), que no se publica: en
     * el puerto 8080 estas rutas siguen cerradas.
     */
    @Bean
    @Order(0)
    SecurityWebFilterChain administracion(ServerHttpSecurity http) {
        return http
                .securityMatcher(EndpointRequest.to("health", "info", "prometheus"))
                .csrf(ServerHttpSecurity.CsrfSpec::disable)
                .authorizeExchange(rutas -> rutas.anyExchange().permitAll())
                .build();
    }

    /**
     * Inicio de sesión: solo el realm de la plataforma y los estilos de sus páginas. La consola de administración y el
     * realm maestro de Keycloak no son accesibles por el gateway.
     */
    @Bean
    @Order(1)
    SecurityWebFilterChain inicioDeSesion(ServerHttpSecurity http) {
        return http
                .securityMatcher(ServerWebExchangeMatchers.pathMatchers("/auth/realms/fintech/**", "/auth/resources/**"))
                .csrf(ServerHttpSecurity.CsrfSpec::disable)
                .cors(ServerHttpSecurity.CorsSpec::disable)         // Keycloak aplica los orígenes de cada aplicación
                .headers(ServerHttpSecurity.HeaderSpec::disable)    // y envía sus propias cabeceras de seguridad
                .authorizeExchange(rutas -> rutas.anyExchange().permitAll())
                .build();
    }

    @Bean
    @Order(2)
    SecurityWebFilterChain api(ServerHttpSecurity http, EscritorErrores errores, CorsConfigurationSource cors) {
        JwtAuthenticationConverter conversor = new JwtAuthenticationConverter();
        conversor.setJwtGrantedAuthoritiesConverter(new ConversorRoles());
        ServerAuthenticationEntryPoint sinToken = (intercambio, e) -> {
            intercambio.getResponse().getHeaders().set(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
            return errores.escribir(intercambio, HttpStatus.UNAUTHORIZED, "NO_AUTENTICADO",
                    "Inicia sesión nuevamente.");
        };
        ServerAccessDeniedHandler sinPermiso = (intercambio, e) -> errores.escribir(intercambio, HttpStatus.FORBIDDEN,
                "SIN_PERMISO", "Tu usuario no tiene permiso para esta operación.");
        return http
                .csrf(ServerHttpSecurity.CsrfSpec::disable)         // la API usa token en cabecera, no cookies
                .httpBasic(ServerHttpSecurity.HttpBasicSpec::disable)
                .formLogin(ServerHttpSecurity.FormLoginSpec::disable)
                .logout(ServerHttpSecurity.LogoutSpec::disable)
                .securityContextRepository(NoOpServerSecurityContextRepository.getInstance())
                .cors(c -> c.configurationSource(cors))
                .authorizeExchange(rutas -> rutas
                        .pathMatchers("/respaldo/**").denyAll()
                        .pathMatchers("/v1/cuentas/**", "/v1/movimientos/**", "/v1/sincronizaciones/**")
                            .access(todos(ROL_CLIENTE, SCOPE_CUENTAS))
                        .pathMatchers("/v1/titular/solicitudes/**", "/v1/titular/auditoria/**")
                            .access(rolYScopeTitular())
                        .pathMatchers("/v1/titular/**").access(todos(ROL_CLIENTE, SCOPE_TITULAR))
                        .pathMatchers("/v1/consentimientos/**", "/v1/alertas/**", "/v1/reglas/**", "/v1/tablero/**")
                            .access(todos(ROL_CLIENTE))
                        .anyExchange().authenticated())
                .oauth2ResourceServer(servidor -> servidor
                        .authenticationEntryPoint(sinToken)
                        .accessDeniedHandler(sinPermiso)
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(
                                new ReactiveJwtAuthenticationConverterAdapter(conversor))))
                .exceptionHandling(e -> e.authenticationEntryPoint(sinToken).accessDeniedHandler(sinPermiso))
                .build();
    }

    @Bean
    CorsConfigurationSource origenesPermitidos(PropiedadesSeguridad propiedades) {
        CorsConfiguration cors = new CorsConfiguration();
        cors.setAllowedOrigins(propiedades.origenesWeb());
        cors.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE"));
        cors.setAllowedHeaders(List.of("Authorization", "Content-Type", "Idempotency-Key", "X-Request-Id"));
        cors.setExposedHeaders(List.of("Location", "Retry-After", "X-RateLimit-Remaining", "X-Cache", "X-Request-Id"));
        cors.setMaxAge(Duration.ofHours(1));
        UrlBasedCorsConfigurationSource fuente = new UrlBasedCorsConfigurationSource();
        fuente.registerCorsConfiguration("/v1/**", cors);
        return fuente;
    }

    private static ReactiveAuthorizationManager<AuthorizationContext> todos(String... requeridos) {
        return (autenticacion, contexto) -> autenticacion
                .map(a -> new AuthorizationDecision(a.isAuthenticated() && permisos(a.getAuthorities())
                        .containsAll(List.of(requeridos))));
    }

    /** Solicitudes y auditoría: el cliente ve lo suyo y el analista de soporte atiende a todos los titulares. */
    private static ReactiveAuthorizationManager<AuthorizationContext> rolYScopeTitular() {
        return (autenticacion, contexto) -> autenticacion.map(a -> {
            Set<String> permisos = permisos(a.getAuthorities());
            return new AuthorizationDecision(a.isAuthenticated() && permisos.contains(SCOPE_TITULAR)
                    && (permisos.contains(ROL_CLIENTE) || permisos.contains(ROL_SOPORTE)));
        });
    }

    private static Set<String> permisos(java.util.Collection<? extends GrantedAuthority> autoridades) {
        return autoridades.stream().map(GrantedAuthority::getAuthority).collect(Collectors.toSet());
    }
}
