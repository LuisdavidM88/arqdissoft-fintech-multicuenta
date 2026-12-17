package ec.udla.fintech.cuentas.dominio;

/** El banco respondió algo que no se puede traducir al modelo común. */
public class RespuestaBancoInvalidaException extends IntegracionBancariaException {

    public RespuestaBancoInvalidaException(BancoId banco, String mensaje, Throwable causa) {
        super(banco, mensaje, causa);
    }
}
