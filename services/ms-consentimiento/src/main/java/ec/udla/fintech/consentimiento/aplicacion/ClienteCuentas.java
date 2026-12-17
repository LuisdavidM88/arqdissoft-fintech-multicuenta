package ec.udla.fintech.consentimiento.aplicacion;

import com.fasterxml.jackson.databind.JsonNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.net.http.HttpClient;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Pide al servicio de cuentas las cuentas del titular, con tiempos límite cortos. Si no responde, el derecho de
 * acceso se atiende igual con los datos propios y se avisa que la respuesta es parcial.
 */
@Component
public class ClienteCuentas {

    private static final Logger LOG = LoggerFactory.getLogger(ClienteCuentas.class);

    private final RestClient cliente;

    public ClienteCuentas(PropiedadesServicioCuentas propiedades) {
        HttpClient http = HttpClient.newBuilder()
                .connectTimeout(propiedades.tiempoConexion())
                .version(HttpClient.Version.HTTP_1_1)
                .build();
        JdkClientHttpRequestFactory fabrica = new JdkClientHttpRequestFactory(http);
        fabrica.setReadTimeout(propiedades.tiempoLectura());
        this.cliente = RestClient.builder().baseUrl(propiedades.url()).requestFactory(fabrica).build();
    }

    public Optional<List<JsonNode>> cuentasDe(UUID titularId) {
        try {
            JsonNode respuesta = cliente.get().uri("/v1/cuentas")
                    .header("X-Titular-Id", titularId.toString())
                    .accept(MediaType.APPLICATION_JSON)
                    .retrieve()
                    .body(JsonNode.class);
            if (respuesta == null || !respuesta.path("cuentas").isArray()) {
                return Optional.empty();
            }
            List<JsonNode> cuentas = new ArrayList<>();
            respuesta.get("cuentas").forEach(cuentas::add);
            return Optional.of(cuentas);
        } catch (RestClientException e) {
            LOG.warn("El servicio de cuentas no respondió; los datos del titular se entregan sin cuentas: {}",
                    e.getMessage());
            return Optional.empty();
        }
    }
}
