package ec.udla.fintech.cuentas.integracion;

import ec.udla.fintech.cuentas.dominio.BancoId;
import ec.udla.fintech.cuentas.dominio.MovimientoBancario;
import ec.udla.fintech.cuentas.dominio.SaldoBancario;

import java.util.List;

/**
 * Estrategia de integración con un banco (patrón Strategy) y a la vez adaptador de su formato al modelo
 * común (patrón Adapter). Cada banco tiene su propia implementación; el resto del servicio solo conoce
 * esta interfaz.
 */
public interface AdaptadorBanco {

    BancoId banco();

    SaldoBancario consultarSaldo(String numeroCuenta);

    List<MovimientoBancario> consultarMovimientos(String numeroCuenta);
}
