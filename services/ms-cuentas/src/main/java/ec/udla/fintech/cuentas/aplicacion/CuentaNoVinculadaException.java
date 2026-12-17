package ec.udla.fintech.cuentas.aplicacion;

import java.util.UUID;

public class CuentaNoVinculadaException extends RuntimeException {

    public CuentaNoVinculadaException(UUID cuentaId) {
        super("No existe una cuenta activa con id " + cuentaId);
    }
}
