package ec.udla.fintech.notificador;

import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;
import java.util.List;
import java.util.Map;

/** Envía las notificaciones push por el servicio de Expo (un mensaje por dispositivo, en una sola llamada). */
@Component
public class EnvioPush {

    private final RestClient cliente;
    private final String url;

    public EnvioPush(PropiedadesNotificador propiedades) {
        HttpClient http = HttpClient.newBuilder().connectTimeout(propiedades.tiempoConexion())
                .version(HttpClient.Version.HTTP_1_1).build();
        JdkClientHttpRequestFactory fabrica = new JdkClientHttpRequestFactory(http);
        fabrica.setReadTimeout(propiedades.tiempoLectura());
        this.cliente = RestClient.builder().requestFactory(fabrica).build();
        this.url = propiedades.push().url();
    }

    /** Devuelve cuántos mensajes se enviaron; lanza excepción si el servicio de push falla. */
    public int enviar(AlertaCreada alerta) {
        List<Map<String, Object>> mensajes = alerta.dispositivos() == null ? List.of() : alerta.dispositivos().stream()
                .map(d -> Map.<String, Object>of(
                        "to", d.tokenPush(),
                        "title", Textos.TITULO,
                        "body", Textos.resumen(alerta),
                        "sound", "default",
                        "priority", "high",
                        "data", Map.of("alertaId", alerta.alertaId().toString())))
                .toList();
        if (mensajes.isEmpty()) {
            return 0;
        }
        cliente.post().uri(url).contentType(MediaType.APPLICATION_JSON).accept(MediaType.APPLICATION_JSON)
                .body(mensajes).retrieve().toBodilessEntity();
        return mensajes.size();
    }
}
