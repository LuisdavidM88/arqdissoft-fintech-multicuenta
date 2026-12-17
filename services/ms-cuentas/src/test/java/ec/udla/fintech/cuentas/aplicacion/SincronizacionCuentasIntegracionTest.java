package ec.udla.fintech.cuentas.aplicacion;

import com.github.tomakehurst.wiremock.stubbing.StubMapping;
import ec.udla.fintech.cuentas.dominio.BancoId;
import ec.udla.fintech.cuentas.dominio.BancoNoDisponibleException;
import ec.udla.fintech.cuentas.dominio.CuentaNoEncontradaEnBancoException;
import ec.udla.fintech.cuentas.dominio.Dinero;
import ec.udla.fintech.cuentas.dominio.TipoCuenta;
import ec.udla.fintech.cuentas.persistencia.CuentaVinculada;
import ec.udla.fintech.cuentas.persistencia.CuentaVinculadaRepositorio;
import ec.udla.fintech.cuentas.persistencia.EstadoCuenta;
import ec.udla.fintech.cuentas.persistencia.MovimientoRegistradoRepositorio;
import ec.udla.fintech.cuentas.soporte.PruebaIntegracionBase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.UUID;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.any;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathMatching;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Prueba de punta a punta del servicio: los tres bancos simulados, los adaptadores reales (con su
 * Circuit Breaker) elegidos por el selector y PostgreSQL 17 con el esquema de Flyway.
 */
class SincronizacionCuentasIntegracionTest extends PruebaIntegracionBase {

    @Autowired
    private ServicioCuentas servicio;

    @Autowired
    private CuentaVinculadaRepositorio cuentas;

    @Autowired
    private MovimientoRegistradoRepositorio movimientos;

    @Test
    void vinculaYSincronizaUnaCuentaDeCadaBancoConFormatosDistintos() {
        UUID titular = autorizado(BancoId.values());
        CuentaVinculada a = servicio.vincular(titular, BancoId.BANCO_A, "2200456789", "Ahorros sueldo");
        CuentaVinculada b = servicio.vincular(titular, BancoId.BANCO_B, "0457812390", "Corriente");
        CuentaVinculada c = servicio.vincular(titular, BancoId.BANCO_C, "7788001122", null);

        assertThat(servicio.sincronizar(a.getId()).cantidadNuevos()).isEqualTo(10);
        assertThat(servicio.sincronizar(b.getId()).cantidadNuevos()).isEqualTo(8);
        assertThat(servicio.sincronizar(c.getId()).cantidadNuevos()).isEqualTo(7);

        CuentaVinculada leidaA = cuentas.findById(a.getId()).orElseThrow();
        assertThat(leidaA.getTipo()).isEqualTo(TipoCuenta.AHORROS);
        assertThat(leidaA.ultimoSaldo()).isEqualTo(Dinero.usd("1380.77"));
        assertThat(leidaA.getNumeroEnmascarado()).isEqualTo("****6789");
        assertThat(leidaA.getNumeroCifrado()).doesNotContain("2200456789");
        assertThat(cuentas.findById(b.getId()).orElseThrow().ultimoSaldo()).isEqualTo(Dinero.usd("2164.38"));
        assertThat(cuentas.findById(c.getId()).orElseThrow().ultimoSaldo()).isEqualTo(Dinero.usd("712.91"));
        assertThat(cuentas.findByTitularIdAndEstadoOrderByVinculadaEnAsc(titular, EstadoCuenta.ACTIVA)).hasSize(3);
    }

    @Test
    void sincronizarDosVecesNoDuplicaMovimientos() {
        CuentaVinculada cuenta = servicio.vincular(autorizado(BancoId.BANCO_A), BancoId.BANCO_A, "2200456789", null);

        ResultadoSincronizacion primera = servicio.sincronizar(cuenta.getId());
        ResultadoSincronizacion segunda = servicio.sincronizar(cuenta.getId());

        assertThat(primera.cantidadNuevos()).isEqualTo(10);
        assertThat(segunda.movimientosRecibidos()).isEqualTo(10);
        assertThat(segunda.cantidadNuevos()).isZero();
        assertThat(movimientos.countByCuentaId(cuenta.getId())).isEqualTo(10);
    }

    @Test
    void noVinculaDosVecesLaMismaCuentaParaElMismoTitular() {
        UUID titular = autorizado(BancoId.values());
        servicio.vincular(titular, BancoId.BANCO_B, "0457812390", null);

        assertThatThrownBy(() -> servicio.vincular(titular, BancoId.BANCO_B, "0457812390", null))
                .isInstanceOf(CuentaYaVinculadaException.class);
    }

    @Test
    void noVinculaUnaCuentaQueElBancoNoReconoce() {
        UUID titular = autorizado(BancoId.values());

        assertThatThrownBy(() -> servicio.vincular(titular, BancoId.BANCO_C, "0000000000", null))
                .isInstanceOf(CuentaNoEncontradaEnBancoException.class);
        assertThat(cuentas.findByTitularIdAndEstadoOrderByVinculadaEnAsc(titular, EstadoCuenta.ACTIVA)).isEmpty();
    }

    @Test
    void rechazaNumerosDeCuentaConFormatoInvalido() {
        assertThatThrownBy(() -> servicio.vincular(autorizado(BancoId.BANCO_A), BancoId.BANCO_A, "12-34", null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void siElBancoEstaCaidoNoGuardaNadaYConservaElUltimoSaldo() {
        CuentaVinculada cuenta = servicio.vincular(autorizado(BancoId.BANCO_B), BancoId.BANCO_B, "0457812390", null);
        StubMapping caida = BANCO_B.stubFor(any(urlPathMatching("/bancob/.*")).atPriority(1)
                .willReturn(aResponse().withStatus(503).withBody("Servicio no disponible")));
        try {
            assertThatThrownBy(() -> servicio.sincronizar(cuenta.getId()))
                    .isInstanceOf(BancoNoDisponibleException.class);
        } finally {
            BANCO_B.removeStub(caida);
        }

        assertThat(movimientos.countByCuentaId(cuenta.getId())).isZero();
        assertThat(cuentas.findById(cuenta.getId()).orElseThrow().ultimoSaldo()).isEqualTo(Dinero.usd("2164.38"));
    }

    @Test
    void desvincularEliminaLosMovimientosDeLaCuenta() {
        UUID titular = autorizado(BancoId.values());
        CuentaVinculada cuenta = servicio.vincular(titular, BancoId.BANCO_C, "7788001122", null);
        servicio.sincronizar(cuenta.getId());

        servicio.desvincular(titular, cuenta.getId());

        assertThat(movimientos.countByCuentaId(cuenta.getId())).isZero();
        assertThat(cuentas.findById(cuenta.getId()).orElseThrow().getEstado()).isEqualTo(EstadoCuenta.REVOCADA);
        assertThatThrownBy(() -> servicio.obtener(titular, cuenta.getId())).isInstanceOf(CuentaNoVinculadaException.class);
    }
}
