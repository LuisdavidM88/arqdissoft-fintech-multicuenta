package ec.udla.fintech.cuentas.aplicacion;

public class CuentaYaVinculadaException extends RuntimeException {

    public CuentaYaVinculadaException() {
        super("La cuenta ya está vinculada para este titular");
    }
}
