package ec.udla.fintech.cuentas.seguridad;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.Map;

/**
 * Cliente de la API HTTP de Vault. Se identifica con AppRole, reutiliza el token mientras Vault lo acepte y, cuando
 * vence (Vault responde 403), se identifica otra vez y repite la operación una sola vez.
 */
public class ClienteVault {

    private final RestClient http;
    private final String roleId;
    private final String secretId;
    private volatile String token;

    public ClienteVault(PropiedadesVault propiedades) {
        SimpleClientHttpRequestFactory fabrica = new SimpleClientHttpRequestFactory();
        fabrica.setConnectTimeout(propiedades.tiempoConexion());
        fabrica.setReadTimeout(propiedades.tiempoLectura());
        this.http = RestClient.builder().baseUrl(propiedades.url()).requestFactory(fabrica).build();
        this.roleId = propiedades.roleId();
        this.secretId = propiedades.secretId();
    }

    /** Ejecuta una operación del motor Transit y devuelve su bloque "data". */
    public JsonNode transit(String operacion, Map<String, ?> cuerpo) {
        String ruta = "/v1/transit/" + operacion;
        try {
            String usado = tokenVigente();
            try {
                return enviar(ruta, cuerpo, usado).path("data");
            } catch (HttpClientErrorException.Forbidden vencido) {
                return enviar(ruta, cuerpo, renovarToken(usado)).path("data");
            }
        } catch (HttpClientErrorException.BadRequest e) {
            // Vault recibió la petición pero el valor no es suyo o fue alterado
            throw new IllegalStateException("Vault rechazó el valor", e);
        } catch (RestClientException e) {
            throw new GestorClavesNoDisponibleException("El gestor de claves no está disponible", e);
        }
    }

    /** true si Vault responde y está desbloqueado. */
    public boolean disponible() {
        try {
            return http.get().uri("/v1/sys/health").retrieve().toBodilessEntity().getStatusCode() == HttpStatus.OK;
        } catch (RestClientException e) {
            return false;
        }
    }

    private String tokenVigente() {
        String actual = token;
        return actual != null ? actual : renovarToken(null);
    }

    /** Si otro hilo ya renovó el token, usa ese en lugar de identificarse de nuevo. */
    private synchronized String renovarToken(String rechazado) {
        if (token == null || token.equals(rechazado)) {
            String nuevo;
            try {
                nuevo = enviar("/v1/auth/approle/login", Map.of("role_id", roleId, "secret_id", secretId), null)
                        .at("/auth/client_token").asText();
            } catch (HttpClientErrorException e) {
                throw new GestorClavesNoDisponibleException("Vault no aceptó la identidad del servicio", e);
            }
            if (nuevo.isBlank()) {
                throw new GestorClavesNoDisponibleException("Vault no entregó un token", null);
            }
            token = nuevo;
        }
        return token;
    }

    private JsonNode enviar(String ruta, Map<String, ?> cuerpo, String conToken) {
        JsonNode respuesta = http.post().uri(ruta)
                .contentType(MediaType.APPLICATION_JSON)
                .headers(h -> {
                    if (conToken != null) {
                        h.set("X-Vault-Token", conToken);
                    }
                })
                .body(cuerpo)
                .retrieve()
                .body(JsonNode.class);
        if (respuesta == null) {
            throw new GestorClavesNoDisponibleException("Vault respondió sin contenido", null);
        }
        return respuesta;
    }
}
