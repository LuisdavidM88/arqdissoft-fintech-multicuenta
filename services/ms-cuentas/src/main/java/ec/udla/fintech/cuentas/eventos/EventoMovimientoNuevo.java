package ec.udla.fintech.cuentas.eventos;

import ec.udla.fintech.cuentas.dominio.BancoId;
import ec.udla.fintech.cuentas.dominio.TipoMovimiento;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Mensaje MovimientoNuevo que se publica en el exchange fm.movimientos con la clave movimiento.nuevo.
 * Lo consumen el detector de movimientos inusuales y el servicio de recomendaciones.
 *
 * <p>No lleva el número de cuenta ni datos del titular más allá de su identificador (minimización, LOPDP).
 * El contexto de gasto permite al detector comparar sin consultar otra base.
 *
 * @param idEvento identificador único; los consumidores lo usan para no procesar dos veces (Idempotent Consumer)
 */
public record EventoMovimientoNuevo(
        UUID idEvento,
        String tipoEvento,
        int version,
        Instant ocurridoEn,
        UUID titularId,
        UUID cuentaId,
        BancoId bancoId,
        UUID movimientoId,
        String idExterno,
        Instant fecha,
        TipoMovimiento tipo,
        BigDecimal monto,
        String moneda,
        String descripcion,
        String comercio,
        ContextoGasto contexto) {

    public static final String TIPO = "MovimientoNuevo";

    /**
     * Gasto de la misma cuenta en los 30 días anteriores al movimiento.
     *
     * @param promedioDebito30Dias null si no hay débitos previos con qué comparar
     */
    public record ContextoGasto(int cantidadDebitos30Dias, BigDecimal promedioDebito30Dias) {
    }
}
