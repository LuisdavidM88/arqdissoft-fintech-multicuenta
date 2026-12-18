package ec.udla.fintech.recomendaciones.dominio;

/**
 * Resultado de clasificar un movimiento.
 *
 * @param servicio nombre de la suscripción reconocida, o null si no es una suscripción
 */
public record Clasificacion(Categoria categoria, String servicio) {
}
