package ec.udla.fintech.cuentas.persistencia;

import ec.udla.fintech.cuentas.dominio.BancoId;

/**
 * Resultado de una sincronización para un banco.
 *
 * @param estado COMPLETADA, BANCO_NO_DISPONIBLE (incluye circuito abierto) o SIN_CONSENTIMIENTO
 */
public record ResultadoBanco(BancoId bancoId, String estado, int movimientosNuevos) {

    public static final String COMPLETADA = "COMPLETADA";
    public static final String BANCO_NO_DISPONIBLE = "BANCO_NO_DISPONIBLE";
    public static final String SIN_CONSENTIMIENTO = "SIN_CONSENTIMIENTO";
}
