package ec.udla.fintech.recomendaciones.eventos;

import java.time.Instant;
import java.util.UUID;

/** Confirmación del servicio de cuentas: borró los movimientos de un banco porque el consentimiento terminó. */
public record EventoDatosEliminados(UUID idEvento, String tipoEvento, int version, Instant ocurridoEn, UUID titularId,
                                    String bancoId, UUID consentimientoId, int cuentasEliminadas,
                                    int movimientosEliminados, boolean soloMovimientos) {
}
