package ec.udla.fintech.cuentas.dominio;

public class CuentaNoEncontradaEnBancoException extends IntegracionBancariaException {

    public CuentaNoEncontradaEnBancoException(BancoId banco, String mensaje) {
        super(banco, mensaje, null);
    }
}
