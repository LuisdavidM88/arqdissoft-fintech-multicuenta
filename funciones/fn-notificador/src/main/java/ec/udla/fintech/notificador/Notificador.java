package ec.udla.fintech.notificador;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Entrega una alerta por los canales que eligió el usuario. Los canales son independientes: si uno falla se
 * intenta el otro. Solo si todos los canales pedidos fallan la función lanza la excepción, y RabbitMQ reintenta
 * (3 veces) antes de dejar el mensaje en notificador.alerta-creada.dlq.
 */
@Component
public class Notificador {

    private static final Logger LOG = LoggerFactory.getLogger(Notificador.class);
    static final String PUSH = "push";
    static final String CORREO = "correo";

    private final EnvioPush push;
    private final EnvioCorreo correo;
    private final ClienteContacto contactos;

    public Notificador(EnvioPush push, EnvioCorreo correo, ClienteContacto contactos) {
        this.push = push;
        this.correo = correo;
        this.contactos = contactos;
    }

    public Resultado notificar(AlertaCreada alerta) {
        if (alerta == null || !alerta.esValida()) {
            throw new IllegalArgumentException("AlertaCreada incompleta");
        }
        List<String> enviados = new ArrayList<>();
        List<String> omitidos = new ArrayList<>();
        List<RuntimeException> fallas = new ArrayList<>();
        if (alerta.pideCanal(PUSH)) {
            try {
                int n = push.enviar(alerta);
                (n > 0 ? enviados : omitidos).add(PUSH);
            } catch (RuntimeException e) {
                LOG.warn("Push de la alerta {} falló: {}", alerta.alertaId(), e.getMessage());
                fallas.add(e);
            }
        }
        if (alerta.pideCanal(CORREO)) {
            try {
                Optional<Contacto> contacto = contactos.de(alerta.titularId());
                if (contacto.isPresent()) {
                    correo.enviar(alerta, contacto.get());
                    enviados.add(CORREO);
                } else {
                    omitidos.add(CORREO);
                }
            } catch (RuntimeException e) {
                LOG.warn("Correo de la alerta {} falló: {}", alerta.alertaId(), e.getMessage());
                fallas.add(e);
            }
        }
        if (enviados.isEmpty() && !fallas.isEmpty()) {
            throw new IllegalStateException("No se pudo entregar la alerta " + alerta.alertaId() + " por ningún canal",
                    fallas.getFirst());
        }
        LOG.info("Alerta {} notificada por {}; sin destino: {}; con falla: {}", alerta.alertaId(), enviados, omitidos,
                fallas.size());
        return new Resultado(enviados, omitidos, fallas.size());
    }

    /** Qué canales se entregaron, cuáles no tenían destino (sin dispositivos o sin correo) y cuántos fallaron. */
    public record Resultado(List<String> enviados, List<String> sinDestino, int fallidos) {
    }
}
