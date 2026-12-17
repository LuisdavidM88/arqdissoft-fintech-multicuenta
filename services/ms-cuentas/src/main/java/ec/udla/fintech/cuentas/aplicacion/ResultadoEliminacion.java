package ec.udla.fintech.cuentas.aplicacion;

/** Cuántas cuentas y movimientos se borraron de un banco al terminar un consentimiento. */
public record ResultadoEliminacion(int cuentas, int movimientos) {
}
