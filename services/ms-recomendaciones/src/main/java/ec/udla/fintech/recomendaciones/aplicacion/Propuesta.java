package ec.udla.fintech.recomendaciones.aplicacion;

import java.math.BigDecimal;

import ec.udla.fintech.recomendaciones.dominio.Estrategia;

/**
 * Recomendación que propone una estrategia en un recálculo.
 *
 * @param clave identifica la misma recomendación entre recálculos (por ejemplo SUSCRIPCION_DUPLICADA:netflix)
 */
public record Propuesta(Estrategia estrategia, String clave, String titulo, String descripcion, BigDecimal ahorroMensual) {
}
