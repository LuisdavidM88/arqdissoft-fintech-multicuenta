package ec.udla.fintech.gateway.filtros;

import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpHeaders;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Reenvía a los microservicios quién es el usuario, según el token ya validado: X-Titular-Id y X-Rol. Las cabeceras que
 * envíe el cliente con esos nombres se descartan, para que nadie se haga pasar por otro titular. El token no sale del
 * gateway. También asigna un X-Request-Id para seguir la petición.
 */
@Component
public class IdentidadFiltro implements GlobalFilter, Ordered {

    static final String TITULAR = "X-Titular-Id";
    static final String ROL = "X-Rol";
    static final String PETICION = "X-Request-Id";
    /** Ruta que pidió el cliente, para mostrarla en los errores aunque la petición se reenvíe al respaldo. */
    public static final String RUTA_ORIGINAL = IdentidadFiltro.class.getName() + ".ruta";
    static final int ORDEN = -100;
    private static final Pattern ID_VALIDO = Pattern.compile("[A-Za-z0-9-]{8,64}");

    @Override
    public Mono<Void> filter(ServerWebExchange intercambio, GatewayFilterChain cadena) {
        String recibido = intercambio.getRequest().getHeaders().getFirst(PETICION);
        String idPeticion = recibido != null && ID_VALIDO.matcher(recibido).matches()
                ? recibido : UUID.randomUUID().toString();
        intercambio.getResponse().getHeaders().set(PETICION, idPeticion);
        intercambio.getAttributes().put(RUTA_ORIGINAL, intercambio.getRequest().getPath().value());

        return intercambio.getPrincipal()
                .ofType(JwtAuthenticationToken.class)
                .map(Optional::of)
                .defaultIfEmpty(Optional.empty())
                .flatMap(usuario -> {
                    ServerHttpRequest peticion = intercambio.getRequest().mutate().headers(cabeceras -> {
                        cabeceras.remove(TITULAR);
                        cabeceras.remove(ROL);
                        cabeceras.set(PETICION, idPeticion);
                        usuario.ifPresent(u -> {
                            cabeceras.set(TITULAR, u.getToken().getSubject());
                            cabeceras.set(ROL, esSoporte(u) ? "soporte" : "cliente");
                            cabeceras.remove(HttpHeaders.AUTHORIZATION);
                        });
                    }).build();
                    return cadena.filter(intercambio.mutate().request(peticion).build());
                });
    }

    private static boolean esSoporte(Authentication usuario) {
        return usuario.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_soporte"));
    }

    @Override
    public int getOrder() {
        return ORDEN;
    }
}
