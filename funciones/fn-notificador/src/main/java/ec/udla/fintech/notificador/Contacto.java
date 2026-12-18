package ec.udla.fintech.notificador;

import java.util.UUID;

/** Respuesta de GET /internal/v1/titulares/{id}/contacto del servicio de consentimiento. */
public record Contacto(UUID titularId, String nombre, String correo) {
}
