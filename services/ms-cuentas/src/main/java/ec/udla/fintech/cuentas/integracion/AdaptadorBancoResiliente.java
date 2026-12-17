package ec.udla.fintech.cuentas.integracion;

import ec.udla.fintech.cuentas.dominio.BancoId;
import ec.udla.fintech.cuentas.dominio.CircuitoAbiertoException;
import ec.udla.fintech.cuentas.dominio.MovimientoBancario;
import ec.udla.fintech.cuentas.dominio.SaldoBancario;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.retry.Retry;

import java.util.List;
import java.util.function.Supplier;

/**
 * Decorador que envuelve el adaptador de un banco con un reintento corto y un Circuit Breaker propio de
 * ese banco (Resilience4j). Si el banco B se cae, su circuito se abre y los bancos A y C siguen igual.
 * El tiempo máximo de cada llamada lo pone el cliente HTTP del adaptador (tiempo de lectura).
 *
 * <p>Orden: Reintento(CircuitBreaker(llamada)). Cada intento cuenta para el circuito y, con el circuito
 * abierto, no se reintenta.
 */
public class AdaptadorBancoResiliente implements AdaptadorBanco {

    private final AdaptadorBanco delegado;
    private final CircuitBreaker circuito;
    private final Retry reintento;

    public AdaptadorBancoResiliente(AdaptadorBanco delegado, CircuitBreaker circuito, Retry reintento) {
        this.delegado = delegado;
        this.circuito = circuito;
        this.reintento = reintento;
    }

    @Override
    public BancoId banco() {
        return delegado.banco();
    }

    @Override
    public SaldoBancario consultarSaldo(String numeroCuenta) {
        return proteger(() -> delegado.consultarSaldo(numeroCuenta));
    }

    @Override
    public List<MovimientoBancario> consultarMovimientos(String numeroCuenta) {
        return proteger(() -> delegado.consultarMovimientos(numeroCuenta));
    }

    public CircuitBreaker circuito() {
        return circuito;
    }

    private <T> T proteger(Supplier<T> llamada) {
        Supplier<T> conCircuito = CircuitBreaker.decorateSupplier(circuito, llamada);
        Supplier<T> traducido = () -> {
            try {
                return conCircuito.get();
            } catch (CallNotPermittedException e) {
                throw new CircuitoAbiertoException(delegado.banco(), e);
            }
        };
        return Retry.decorateSupplier(reintento, traducido).get();
    }

    /** Nombre de la instancia de Resilience4j para cada banco (banco-a, banco-b, banco-c). */
    public static String nombreInstancia(BancoId banco) {
        return banco.name().toLowerCase(java.util.Locale.ROOT).replace('_', '-');
    }
}
