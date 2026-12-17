package ec.udla.fintech.cuentas.dominio;

/** El banco no respondió a tiempo o respondió con un error 5xx. Es el caso que atenderá el Circuit Breaker. */
public class BancoNoDisponibleException extends IntegracionBancariaException {

    public BancoNoDisponibleException(BancoId banco, String mensaje, Throwable causa) {
        super(banco, mensaje, causa);
    }
}
