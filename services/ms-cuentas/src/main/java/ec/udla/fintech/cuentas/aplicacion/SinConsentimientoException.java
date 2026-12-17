package ec.udla.fintech.cuentas.aplicacion;

import ec.udla.fintech.cuentas.dominio.BancoId;

/** No hay un consentimiento vigente que permita consultar ese banco (422 SIN_CONSENTIMIENTO). */
public class SinConsentimientoException extends RuntimeException {

    private final BancoId banco;

    public SinConsentimientoException(BancoId banco) {
        super("No hay un consentimiento vigente para " + banco);
        this.banco = banco;
    }

    public BancoId getBanco() {
        return banco;
    }
}
