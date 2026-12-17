package ec.udla.fintech.cuentas.aplicacion;

/**
 * BANCO: saldo obtenido del banco (directamente o desde Redis, con menos de 5 minutos).
 * CACHE: el banco no respondió y se muestra el último saldo conocido.
 */
public enum FuenteSaldo {
    BANCO,
    CACHE
}
