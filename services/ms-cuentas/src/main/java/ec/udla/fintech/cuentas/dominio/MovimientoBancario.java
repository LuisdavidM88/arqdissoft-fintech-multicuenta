package ec.udla.fintech.cuentas.dominio;

import java.time.Instant;

/**
 * Movimiento en el modelo común. El importe siempre es positivo y el sentido lo da el tipo.
 *
 * @param idExterno identificador estable del movimiento en el banco; sirve para no registrarlo dos veces
 * @param comercio  nombre del comercio cuando el banco lo informa (solo el banco A), si no null
 */
public record MovimientoBancario(
        String idExterno,
        BancoId banco,
        Instant fecha,
        TipoMovimiento tipo,
        Dinero importe,
        String descripcion,
        String comercio) {
}
