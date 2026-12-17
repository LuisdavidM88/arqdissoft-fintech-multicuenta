package ec.udla.fintech.cuentas.integracion.bancoc;

import ec.udla.fintech.cuentas.dominio.MovimientoBancario;
import ec.udla.fintech.cuentas.dominio.SaldoBancario;

import java.util.List;

/** Resultado de leer un extracto CSV del banco C: el saldo final y los movimientos del período. */
record ExtractoBancoC(SaldoBancario saldo, List<MovimientoBancario> movimientos) {
}
