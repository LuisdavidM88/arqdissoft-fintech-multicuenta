package ec.udla.fintech.cuentas.soporte;

import ec.udla.fintech.cuentas.dominio.BancoId;
import ec.udla.fintech.cuentas.dominio.MovimientoBancario;
import ec.udla.fintech.cuentas.dominio.SaldoBancario;
import ec.udla.fintech.cuentas.integracion.AdaptadorBanco;

import java.util.List;

/** Adaptador en memoria para probar el selector sin red. */
public record AdaptadorFalso(BancoId banco) implements AdaptadorBanco {

    @Override
    public SaldoBancario consultarSaldo(String numeroCuenta) {
        throw new UnsupportedOperationException();
    }

    @Override
    public List<MovimientoBancario> consultarMovimientos(String numeroCuenta) {
        return List.of();
    }
}
