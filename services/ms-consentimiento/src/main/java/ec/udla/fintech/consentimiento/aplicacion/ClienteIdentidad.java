package ec.udla.fintech.consentimiento.aplicacion;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.net.http.HttpClient;
import java.util.UUID;

/**
 * Borra usuarios en Keycloak por la red interna. El servicio se identifica con su propio cliente (client credentials),
 * que solo tiene permiso para administrar usuarios del realm.
 */
@Component
public class ClienteIdentidad {

    private final RestClient cliente;
    private final PropiedadesServicioIdentidad propiedades;

    public ClienteIdentidad(PropiedadesServicioIdentidad propiedades) {
        this.propiedades = propiedades;
        HttpClient http = HttpClient.newBuilder()
                .connectTimeout(propiedades.tiempoConexion())
                .version(HttpClient.Version.HTTP_1_1)
                .build();
        JdkClientHttpRequestFactory fabrica = new JdkClientHttpRequestFactory(http);
        fabrica.setReadTimeout(propiedades.tiempoLectura());
        this.cliente = RestClient.builder().baseUrl(propiedades.url()).requestFactory(fabrica).build();
    }

    /** Idempotente: si el usuario ya no existe, se da por borrado. */
    public void borrarUsuario(UUID titularId) {
        try {
            cliente.delete().uri("/auth/admin/realms/{realm}/users/{id}", propiedades.realm(), titularId)
                    .headers(cabeceras -> cabeceras.setBearerAuth(token()))
                    .retrieve()
                    .toBodilessEntity();
        } catch (HttpClientErrorException e) {
            if (e.getStatusCode() != HttpStatus.NOT_FOUND) {
                throw e;
            }
        }
    }

    private String token() {
        MultiValueMap<String, String> formulario = new LinkedMultiValueMap<>();
        formulario.add("grant_type", "client_credentials");
        formulario.add("client_id", propiedades.cliente());
        formulario.add("client_secret", propiedades.secreto());
        JsonNode respuesta = cliente.post()
                .uri("/auth/realms/{realm}/protocol/openid-connect/token", propiedades.realm())
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(formulario)
                .retrieve()
                .body(JsonNode.class);
        if (respuesta == null || !respuesta.hasNonNull("access_token")) {
            throw new RestClientException("Keycloak no entregó el token del servicio");
        }
        return respuesta.get("access_token").asText();
    }
}
