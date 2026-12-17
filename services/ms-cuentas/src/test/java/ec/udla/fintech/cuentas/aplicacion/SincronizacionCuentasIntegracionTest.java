package ec.udla.fintech.cuentas.aplicacion;

import com.github.tomakehurst.wiremock.WireMockServer;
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
import ec.udla.fintech.cuentas.soporte.BancoSimulado;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.UUID;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.any;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathMatching;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Prueba de punta a punta del servicio: los tres bancos simulados (mismos mappings que docker-compose),
 * los adaptadores reales elegidos por el selector y PostgreSQL 17 con el esquema de Flyway.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@Testcontainers
class SincronizacionCuentasIntegracionTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17-alpine");

    static final WireMockServer bancoA = BancoSimulado.iniciar("banco-a");
    static final WireMockServer bancoB = BancoSimulado.iniciar("banco-b");
    static final WireMockServer bancoC = BancoSimulado.iniciar("banco-c");

    @DynamicPropertySource
    static void direccionesDeLosBancos(DynamicPropertyRegistry registro) {
        registro.add("bancos.a.url", bancoA::baseUrl);
        registro.add("bancos.b.url", bancoB::baseUrl);
        registro.add("bancos.c.url", bancoC::baseUrl);
        registro.add("bancos.tiempo-lectura", () -> "1s");
    }

    @AfterAll
    static void detenerBancos() {
        bancoA.stop();
        bancoB.stop();
        bancoC.stop();
    }

    @Autowired
    private ServicioCuentas servicio;

    @Autowired
    private CuentaVinculadaRepositorio cuentas;

    @Autowired
    private MovimientoRegistradoRepositorio movimientos;

    @Test
    void vinculaYSincronizaUnaCuentaDeCadaBancoConFormatosDistintos() {
        UUID titular = UUID.randomUUID();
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
        CuentaVinculada cuenta = servicio.vincular(UUID.randomUUID(), BancoId.BANCO_A, "2200456789", null);

        ResultadoSincronizacion primera = servicio.sincronizar(cuenta.getId());
        ResultadoSincronizacion segunda = servicio.sincronizar(cuenta.getId());

        assertThat(primera.cantidadNuevos()).isEqualTo(10);
        assertThat(segunda.movimientosRecibidos()).isEqualTo(10);
        assertThat(segunda.cantidadNuevos()).isZero();
        assertThat(movimientos.countByCuentaId(cuenta.getId())).isEqualTo(10);
    }

    @Test
    void noVinculaDosVecesLaMismaCuentaParaElMismoTitular() {
        UUID titular = UUID.randomUUID();
        servicio.vincular(titular, BancoId.BANCO_B, "0457812390", null);

        assertThatThrownBy(() -> servicio.vincular(titular, BancoId.BANCO_B, "0457812390", null))
                .isInstanceOf(CuentaYaVinculadaException.class);
    }

    @Test
    void noVinculaUnaCuentaQueElBancoNoReconoce() {
        UUID titular = UUID.randomUUID();

        assertThatThrownBy(() -> servicio.vincular(titular, BancoId.BANCO_C, "0000000000", null))
                .isInstanceOf(CuentaNoEncontradaEnBancoException.class);
        assertThat(cuentas.findByTitularIdAndEstadoOrderByVinculadaEnAsc(titular, EstadoCuenta.ACTIVA)).isEmpty();
    }

    @Test
    void rechazaNumerosDeCuentaConFormatoInvalido() {
        assertThatThrownBy(() -> servicio.vincular(UUID.randomUUID(), BancoId.BANCO_A, "12-34", null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void siElBancoEstaCaidoNoGuardaNadaYConservaElUltimoSaldo() {
        CuentaVinculada cuenta = servicio.vincular(UUID.randomUUID(), BancoId.BANCO_B, "0457812390", null);
        StubMapping caida = bancoB.stubFor(any(urlPathMatching("/bancob/.*")).atPriority(1)
                .willReturn(aResponse().withStatus(503).withBody("Servicio no disponible")));
        try {
            assertThatThrownBy(() -> servicio.sincronizar(cuenta.getId()))
                    .isInstanceOf(BancoNoDisponibleException.class);
        } finally {
            bancoB.removeStub(caida);
        }

        assertThat(movimientos.countByCuentaId(cuenta.getId())).isZero();
        assertThat(cuentas.findById(cuenta.getId()).orElseThrow().ultimoSaldo()).isEqualTo(Dinero.usd("2164.38"));
    }
}
