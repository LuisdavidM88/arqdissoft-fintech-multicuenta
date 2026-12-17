package ec.udla.fintech.cuentas.eventos;

import ec.udla.fintech.cuentas.dominio.BancoId;

import java.time.Instant;
import java.util.UUID;

/**
 * Confirma al servicio de consentimiento que se borraron los datos de un banco; queda en la auditoría del titular.
 * No lleva números de cuenta, solo cantidades.
 */
public record EventoDatosEliminados(UUID idEvento, String tipoEvento, int version, Instant ocurridoEn, UUID titularId,
                                    BancoId bancoId, UUID consentimientoId, int cuentasEliminadas,
                                    int movimientosEliminados, boolean soloMovimientos) {

    public static final String TIPO = "DatosEliminados";
}
