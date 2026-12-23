package ec.udla.fintech.gateway.filtros;

import ec.udla.fintech.gateway.errores.EscritorErrores;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.cloud.gateway.filter.ratelimit.RedisRateLimiter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.net.InetSocketAddress;
import java.security.Principal;

/**
 * Límite de peticiones por usuario; sincronizar tiene uno propio y más bajo porque llama a los bancos. En el inicio de
 * sesión todavía no hay usuario y se limita por dirección IP. Si Redis no responde se deja pasar: es preferible perder
 * el límite por un momento que dejar a los usuarios sin servicio.
 */
@Component
public class LimitePeticionesFiltro implements GlobalFilter, Ordered {

    static final String GENERAL = "general";
    static final String SINCRONIZACION = "sincronizacion";
    static final String INICIO_DE_SESION = "inicio-sesion";

    private final RedisRateLimiter limitador;
    private final EscritorErrores errores;

    public LimitePeticionesFiltro(RedisRateLimiter limitador, EscritorErrores errores) {
        this.limitador = limitador;
        this.errores = errores;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange intercambio, GatewayFilterChain cadena) {
        String ruta = intercambio.getRequest().getPath().value();
        if (ruta.startsWith("/auth/resources/")) {
            return cadena.filter(intercambio);   // estilos e imágenes de las páginas de inicio de sesión
        }
        String cubo = cubo(intercambio, ruta);
        return intercambio.getPrincipal().map(Principal::getName)
                .defaultIfEmpty(direccion(intercambio))
                .flatMap(quien -> limitador.isAllowed(cubo, quien))
                .flatMap(resultado -> {
                    String restantes = resultado.getHeaders().get(RedisRateLimiter.REMAINING_HEADER);
                    if (restantes != null && !restantes.startsWith("-")) {
                        intercambio.getResponse().getHeaders().set(RedisRateLimiter.REMAINING_HEADER, restantes);
                    }
                    if (resultado.isAllowed()) {
                        return cadena.filter(intercambio);
                    }
                    intercambio.getResponse().getHeaders().set(HttpHeaders.RETRY_AFTER, "1");
                    return errores.escribir(intercambio, HttpStatus.TOO_MANY_REQUESTS, "LIMITE_SUPERADO",
                            "Demasiadas peticiones; intenta en unos segundos.");
                });
    }

    private static String cubo(ServerWebExchange intercambio, String ruta) {
        if (ruta.startsWith("/auth/")) {
            return INICIO_DE_SESION;
        }
        boolean sincroniza = ruta.startsWith("/v1/sincronizaciones")
                && HttpMethod.POST.equals(intercambio.getRequest().getMethod());
        return sincroniza ? SINCRONIZACION : GENERAL;
    }

    private static String direccion(ServerWebExchange intercambio) {
        InetSocketAddress remota = intercambio.getRequest().getRemoteAddress();
        return remota == null || remota.getAddress() == null ? "desconocida" : remota.getAddress().getHostAddress();
    }

    @Override
    public int getOrder() {
        return IdentidadFiltro.ORDEN + 10;
    }
}
