package ec.udla.fintech.consentimiento.aplicacion;

import java.util.UUID;

/** Datos mínimos para enviar una alerta por correo. */
public record ContactoTitular(UUID titularId, String nombre, String correo) {
}
