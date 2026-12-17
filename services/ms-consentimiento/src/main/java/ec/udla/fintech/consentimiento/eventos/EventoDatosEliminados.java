package ec.udla.fintech.consentimiento.eventos;

import ec.udla.fintech.consentimiento.dominio.BancoId;

import java.time.Instant;
import java.util.UUID;

/**
 * Confirmación del servicio de cuentas: borró los datos de un banco porque el consentimiento terminó.
 *
 * @param soloMovimientos true si solo se borraron movimientos (el titular conserva el alcance SALDOS)
 */
public record EventoDatosEliminados(UUID idEvento, String tipoEvento, int version, Instant ocurridoEn, UUID titularId,
                                    BancoId bancoId, UUID consentimientoId, int cuentasEliminadas,
                                    int movimientosEliminados, boolean soloMovimientos) {
}
