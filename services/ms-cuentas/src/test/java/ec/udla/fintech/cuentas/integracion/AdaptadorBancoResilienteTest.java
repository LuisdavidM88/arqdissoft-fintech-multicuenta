package ec.udla.fintech.cuentas.integracion;

import ec.udla.fintech.cuentas.dominio.BancoId;
import ec.udla.fintech.cuentas.dominio.BancoNoDisponibleException;
import ec.udla.fintech.cuentas.dominio.CircuitoAbiertoException;
import ec.udla.fintech.cuentas.dominio.CuentaNoEncontradaEnBancoException;
import ec.udla.fintech.cuentas.dominio.Dinero;
import ec.udla.fintech.cuentas.dominio.MovimientoBancario;
import ec.udla.fintech.cuentas.dominio.SaldoBancario;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.retry.Retry;
import io.github.resilience4j.retry.RetryConfig;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Comportamiento del Circuit Breaker y del reintento, con la misma configuración de excepciones que application.yml. */
class AdaptadorBancoResilienteTest {

    private static final SaldoBancario SALDO = new SaldoBancario(BancoId.BANCO_B, null, Dinero.usd("10.00"),
            Dinero.usd("10.00"), Instant.now());

    /** Banco falso: cada llamada toma el siguiente comportamiento de la cola (o repite el último). */
    private static final class BancoFalso implements AdaptadorBanco {
        private final Deque<Supplier<SaldoBancario>> comportamientos = new ArrayDeque<>();
        private Supplier<SaldoBancario> ultimo = () -> SALDO;
        private int llamadas;

        void luego(Supplier<SaldoBancario> comportamiento) {
            comportamientos.add(comportamiento);
        }

        void siempre(Supplier<SaldoBancario> comportamiento) {
            comportamientos.clear();
            ultimo = comportamiento;
        }

        @Override
        public BancoId banco() {
            return BancoId.BANCO_B;
        }

        @Override
        public SaldoBancario consultarSaldo(String numeroCuenta) {
            llamadas++;
            Supplier<SaldoBancario> siguiente = comportamientos.poll();
            return (siguiente != null ? siguiente : ultimo).get();
        }

        @Override
        public List<MovimientoBancario> consultarMovimientos(String numeroCuenta) {
            return List.of();
        }
    }

    private static Supplier<SaldoBancario> caido() {
        return () -> {
            throw new BancoNoDisponibleException(BancoId.BANCO_B, "HTTP 503", null);
        };
    }

    private static CircuitBreaker circuito() {
        return CircuitBreaker.of("banco-b", CircuitBreakerConfig.custom()
                .slidingWindowType(CircuitBreakerConfig.SlidingWindowType.COUNT_BASED)
                .slidingWindowSize(4)
                .minimumNumberOfCalls(4)
                .failureRateThreshold(50)
                .waitDurationInOpenState(Duration.ofMillis(200))
                .permittedNumberOfCallsInHalfOpenState(2)
                .recordExceptions(BancoNoDisponibleException.class)
                .ignoreExceptions(CuentaNoEncontradaEnBancoException.class)
                .build());
    }

    private static Retry reintento(int intentos) {
        return Retry.of("banco-b", RetryConfig.custom()
                .maxAttempts(intentos)
                .waitDuration(Duration.ofMillis(10))
                .retryExceptions(BancoNoDisponibleException.class)
                .ignoreExceptions(CircuitoAbiertoException.class)
                .build());
    }

    @Test
    void abreElCircuitoTrasVariasFallasYDejaDeLlamarAlBanco() {
        BancoFalso banco = new BancoFalso();
        banco.siempre(caido());
        AdaptadorBancoResiliente resiliente = new AdaptadorBancoResiliente(banco, circuito(), reintento(1));

        for (int i = 0; i < 4; i++) {
            assertThatThrownBy(() -> resiliente.consultarSaldo("0457812390")).isInstanceOf(BancoNoDisponibleException.class);
        }
        assertThat(resiliente.circuito().getState()).isEqualTo(CircuitBreaker.State.OPEN);

        int llamadasAntes = banco.llamadas;
        assertThatThrownBy(() -> resiliente.consultarSaldo("0457812390")).isInstanceOf(CircuitoAbiertoException.class);
        assertThat(banco.llamadas).isEqualTo(llamadasAntes);
    }

    @Test
    void pasaASemiabiertoYSeCierraCuandoElBancoSeRecupera() throws InterruptedException {
        BancoFalso banco = new BancoFalso();
        banco.siempre(caido());
        CircuitBreaker circuito = circuito();
        AdaptadorBancoResiliente resiliente = new AdaptadorBancoResiliente(banco, circuito, reintento(1));
        for (int i = 0; i < 4; i++) {
            assertThatThrownBy(() -> resiliente.consultarSaldo("0457812390")).isInstanceOf(BancoNoDisponibleException.class);
        }
        assertThat(circuito.getState()).isEqualTo(CircuitBreaker.State.OPEN);

        Thread.sleep(250);
        banco.siempre(() -> SALDO);
        assertThat(resiliente.consultarSaldo("0457812390")).isEqualTo(SALDO);
        assertThat(circuito.getState()).isEqualTo(CircuitBreaker.State.HALF_OPEN);
        assertThat(resiliente.consultarSaldo("0457812390")).isEqualTo(SALDO);

        assertThat(circuito.getState()).isEqualTo(CircuitBreaker.State.CLOSED);
    }

    @Test
    void unaCuentaInexistenteNoCuentaComoFallaDelBanco() {
        BancoFalso banco = new BancoFalso();
        banco.siempre(() -> {
            throw new CuentaNoEncontradaEnBancoException(BancoId.BANCO_B, "no existe");
        });
        AdaptadorBancoResiliente resiliente = new AdaptadorBancoResiliente(banco, circuito(), reintento(2));

        for (int i = 0; i < 10; i++) {
            assertThatThrownBy(() -> resiliente.consultarSaldo("1111111111"))
                    .isInstanceOf(CuentaNoEncontradaEnBancoException.class);
        }

        assertThat(resiliente.circuito().getState()).isEqualTo(CircuitBreaker.State.CLOSED);
        assertThat(banco.llamadas).isEqualTo(10);
    }

    @Test
    void reintentaUnaVezAnteUnaFallaPasajera() {
        BancoFalso banco = new BancoFalso();
        banco.luego(caido());
        banco.luego(() -> SALDO);
        AdaptadorBancoResiliente resiliente = new AdaptadorBancoResiliente(banco, circuito(), reintento(2));

        assertThat(resiliente.consultarSaldo("0457812390")).isEqualTo(SALDO);
        assertThat(banco.llamadas).isEqualTo(2);
    }

    @Test
    void noReintentaCuandoElCircuitoEstaAbierto() {
        BancoFalso banco = new BancoFalso();
        CircuitBreaker circuito = circuito();
        Retry reintento = reintento(2);
        circuito.transitionToOpenState();
        AdaptadorBancoResiliente resiliente = new AdaptadorBancoResiliente(banco, circuito, reintento);

        assertThatThrownBy(() -> resiliente.consultarSaldo("0457812390")).isInstanceOf(CircuitoAbiertoException.class);

        assertThat(banco.llamadas).isZero();
        assertThat(reintento.getMetrics().getNumberOfFailedCallsWithoutRetryAttempt()).isEqualTo(1);
    }

    @Test
    void cadaBancoTieneSuPropioNombreDeCircuito() {
        assertThat(AdaptadorBancoResiliente.nombreInstancia(BancoId.BANCO_A)).isEqualTo("banco-a");
        assertThat(AdaptadorBancoResiliente.nombreInstancia(BancoId.BANCO_C)).isEqualTo("banco-c");
    }
}
