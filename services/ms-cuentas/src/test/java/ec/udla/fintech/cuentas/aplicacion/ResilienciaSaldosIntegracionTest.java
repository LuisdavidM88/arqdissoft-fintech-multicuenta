package ec.udla.fintech.cuentas.aplicacion;

import com.github.tomakehurst.wiremock.stubbing.StubMapping;
import ec.udla.fintech.cuentas.cache.CacheSaldos;
import ec.udla.fintech.cuentas.dominio.BancoId;
import ec.udla.fintech.cuentas.dominio.Dinero;
import ec.udla.fintech.cuentas.persistencia.CuentaVinculada;
import ec.udla.fintech.cuentas.persistencia.CuentaVinculadaRepositorio;
import ec.udla.fintech.cuentas.soporte.PruebaIntegracionBase;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.util.UUID;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.any;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathMatching;
import static org.assertj.core.api.Assertions.assertThat;

/** Cache-Aside en Redis, respaldo con el último saldo y Circuit Breaker por banco, con infraestructura real. */
class ResilienciaSaldosIntegracionTest extends PruebaIntegracionBase {

    @Autowired
    private ServicioCuentas servicioCuentas;

    @Autowired
    private ServicioSaldos servicioSaldos;

    @Autowired
    private CuentaVinculadaRepositorio cuentas;

    @Autowired
    private StringRedisTemplate redis;

    private int consultasDeSaldoAlBancoB() {
        return BANCO_B.countRequestsMatching(getRequestedFor(urlPathEqualTo("/bancob/servicios/saldo")).build()).getCount();
    }

    private StubMapping bancoBCaido() {
        return BANCO_B.stubFor(any(urlPathMatching("/bancob/.*")).atPriority(1)
                .willReturn(aResponse().withStatus(503).withBody("Servicio no disponible")));
    }

    @Test
    void sirveElSaldoDesdeRedisSinVolverAConsultarAlBanco() {
        CuentaVinculada cuenta = servicioCuentas.vincular(autorizado(BancoId.BANCO_B), BancoId.BANCO_B, "0457812390", null);
        assertThat(consultasDeSaldoAlBancoB()).isEqualTo(1);

        SaldoConsultado saldo = servicioSaldos.consultar(cuenta);

        assertThat(saldo.origen()).isEqualTo("REDIS");
        assertThat(saldo.fuente()).isEqualTo(FuenteSaldo.BANCO);
        assertThat(saldo.saldo()).isEqualTo(Dinero.usd("2164.38"));
        assertThat(consultasDeSaldoAlBancoB()).isEqualTo(1);
        Long segundosDeVida = redis.getExpire(CacheSaldos.clave(cuenta.getId()));
        assertThat(segundosDeVida).isBetween(1L, 300L);
    }

    @Test
    void sinCacheConsultaAlBancoYVuelveAGuardarEnRedis() {
        CuentaVinculada cuenta = servicioCuentas.vincular(autorizado(BancoId.BANCO_B), BancoId.BANCO_B, "0457812390", null);
        redis.delete(CacheSaldos.clave(cuenta.getId()));

        SaldoConsultado saldo = servicioSaldos.consultar(cuenta);

        assertThat(saldo.origen()).isEqualTo("BANCO");
        assertThat(consultasDeSaldoAlBancoB()).isEqualTo(2);
        assertThat(redis.hasKey(CacheSaldos.clave(cuenta.getId()))).isTrue();
    }

    @Test
    void siElBancoEstaCaidoRespondeConElUltimoSaldoGuardado() {
        CuentaVinculada cuenta = servicioCuentas.vincular(autorizado(BancoId.BANCO_B), BancoId.BANCO_B, "0457812390", null);
        redis.delete(CacheSaldos.clave(cuenta.getId()));
        bancoBCaido();

        SaldoConsultado saldo = servicioSaldos.consultar(cuentas.findById(cuenta.getId()).orElseThrow());

        assertThat(saldo.fuente()).isEqualTo(FuenteSaldo.CACHE);
        assertThat(saldo.origen()).isEqualTo("RESPALDO");
        assertThat(saldo.esReciente()).isFalse();
        assertThat(saldo.saldo()).isEqualTo(Dinero.usd("2164.38"));
    }

    @Test
    void elCircuitoDelBancoCaidoSeAbreYDejaDeLlamarleSinAfectarALosDemas() throws InterruptedException {
        UUID titular = autorizado(BancoId.values());
        CuentaVinculada cuentaB = servicioCuentas.vincular(titular, BancoId.BANCO_B, "0457812390", null);
        CuentaVinculada cuentaA = servicioCuentas.vincular(titular, BancoId.BANCO_A, "2200456789", null);
        StubMapping caida = bancoBCaido();

        // Cada consulta hace 2 intentos (1 reintento); con 5 llamadas y 50 % de fallas el circuito se abre
        for (int i = 0; i < 3; i++) {
            redis.delete(CacheSaldos.clave(cuentaB.getId()));
            assertThat(servicioSaldos.consultar(cuentaB).fuente()).isEqualTo(FuenteSaldo.CACHE);
        }
        CircuitBreaker circuitoB = circuitos.circuitBreaker("banco-b");
        assertThat(circuitoB.getState()).isEqualTo(CircuitBreaker.State.OPEN);

        int consultasAntes = consultasDeSaldoAlBancoB();
        redis.delete(CacheSaldos.clave(cuentaB.getId()));
        assertThat(servicioSaldos.consultar(cuentaB).fuente()).isEqualTo(FuenteSaldo.CACHE);
        assertThat(consultasDeSaldoAlBancoB()).isEqualTo(consultasAntes);

        // El banco A no se ve afectado
        redis.delete(CacheSaldos.clave(cuentaA.getId()));
        assertThat(servicioSaldos.consultar(cuentaA).origen()).isEqualTo("BANCO");
        assertThat(circuitos.circuitBreaker("banco-a").getState()).isEqualTo(CircuitBreaker.State.CLOSED);

        // El banco B se recupera: tras la espera el circuito pasa a semiabierto y se cierra con 3 llamadas buenas
        BANCO_B.removeStub(caida);
        Thread.sleep(2500);
        for (int i = 0; i < 3; i++) {
            redis.delete(CacheSaldos.clave(cuentaB.getId()));
            assertThat(servicioSaldos.consultar(cuentaB).origen()).isEqualTo("BANCO");
        }
        assertThat(circuitoB.getState()).isEqualTo(CircuitBreaker.State.CLOSED);
    }
}
