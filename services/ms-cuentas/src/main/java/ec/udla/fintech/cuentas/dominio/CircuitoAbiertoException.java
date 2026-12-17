package ec.udla.fintech.cuentas.dominio;

/**
 * El Circuit Breaker del banco está abierto: el banco falló varias veces seguidas y, durante un tiempo,
 * no se le envían más llamadas. Es un caso particular de banco no disponible.
 */
public class CircuitoAbiertoException extends BancoNoDisponibleException {

    public CircuitoAbiertoException(BancoId banco, Throwable causa) {
        super(banco, "Circuito abierto: el " + banco + " falló varias veces y no se le envían llamadas por ahora", causa);
    }
}
