package ec.udla.fintech.cuentas.aplicacion;

import ec.udla.fintech.cuentas.dominio.BancoId;
import ec.udla.fintech.cuentas.dominio.Dinero;
import ec.udla.fintech.cuentas.persistencia.MovimientoRegistrado;

import java.util.List;
import java.util.UUID;

/**
 * Resultado de sincronizar una cuenta. Los movimientos nuevos son los que, en la parte 2, se publicarán
 * como eventos MovimientoNuevo.
 */
public record ResultadoSincronizacion(
        UUID cuentaId,
        BancoId banco,
        Dinero saldo,
        int movimientosRecibidos,
        List<MovimientoRegistrado> movimientosNuevos) {

    public int cantidadNuevos() {
        return movimientosNuevos.size();
    }
}
