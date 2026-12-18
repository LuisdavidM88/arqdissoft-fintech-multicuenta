package ec.udla.fintech.notificador;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;
import java.util.Optional;
import java.util.UUID;

/**
 * Pide el correo del titular al servicio de consentimiento, que es su dueño. El evento no trae el correo
 * (minimización) y cada consulta queda en la auditoría del titular.
 */
@Component
public class ClienteContacto {

    static final String SERVICIO = "fn-notificador";

    private final RestClient cliente;

    public ClienteContacto(PropiedadesNotificador propiedades) {
        HttpClient http = HttpClient.newBuilder().connectTimeout(propiedades.tiempoConexion())
                .version(HttpClient.Version.HTTP_1_1).build();
        JdkClientHttpRequestFactory fabrica = new JdkClientHttpRequestFactory(http);
        fabrica.setReadTimeout(propiedades.tiempoLectura());
        this.cliente = RestClient.builder().baseUrl(propiedades.consentimiento().url()).requestFactory(fabrica).build();
    }

    /** Vacío si el titular no registró un correo. */
    public Optional<Contacto> de(UUID titularId) {
        try {
            return Optional.ofNullable(cliente.get().uri("/internal/v1/titulares/{id}/contacto", titularId)
                    .header("X-Servicio", SERVICIO).accept(MediaType.APPLICATION_JSON)
                    .retrieve().body(Contacto.class));
        } catch (HttpClientErrorException e) {
            if (e.getStatusCode() == HttpStatus.NOT_FOUND) {
                return Optional.empty();
            }
            throw e;
        }
    }
}
