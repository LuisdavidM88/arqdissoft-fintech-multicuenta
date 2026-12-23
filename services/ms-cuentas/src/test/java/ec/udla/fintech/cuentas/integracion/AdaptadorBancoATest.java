package ec.udla.fintech.cuentas.integracion;

import com.github.tomakehurst.wiremock.WireMockServer;
import ec.udla.fintech.cuentas.dominio.BancoId;
import ec.udla.fintech.cuentas.dominio.BancoNoDisponibleException;
import ec.udla.fintech.cuentas.dominio.CredencialesBancoRechazadasException;
import ec.udla.fintech.cuentas.dominio.CuentaNoEncontradaEnBancoException;
import ec.udla.fintech.cuentas.dominio.Dinero;
import ec.udla.fintech.cuentas.dominio.MovimientoBancario;
import ec.udla.fintech.cuentas.dominio.SaldoBancario;
import ec.udla.fintech.cuentas.dominio.TipoCuenta;
import ec.udla.fintech.cuentas.dominio.TipoMovimiento;
import ec.udla.fintech.cuentas.integracion.bancoa.AdaptadorBancoA;
import ec.udla.fintech.cuentas.soporte.BancoSimulado;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

import java.time.Instant;
import java.util.List;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.any;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathMatching;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AdaptadorBancoATest {

    private static WireMockServer banco;

    @BeforeAll
    static void iniciar() {
        banco = BancoSimulado.iniciar("banco-a");
    }

    @AfterAll
    static void detener() {
        banco.stop();
    }

    @AfterEach
    void restaurar() {
        banco.resetToDefaultMappings();
        banco.resetRequests();
    }

    private AdaptadorBancoA adaptador() {
        return new AdaptadorBancoA(BancoSimulado.propiedadesUnBanco(banco.baseUrl()), RestClient.builder());
    }

    @Test
    void traduceElSaldoJsonAlModeloComun() {
        SaldoBancario saldo = adaptador().consultarSaldo("2200456789");

        assertThat(saldo.banco()).isEqualTo(BancoId.BANCO_A);
        assertThat(saldo.tipoCuenta()).isEqualTo(TipoCuenta.AHORROS);
        assertThat(saldo.disponible()).isEqualTo(Dinero.usd("1380.77"));
        assertThat(saldo.contable()).isEqualTo(Dinero.usd("1380.77"));
        assertThat(saldo.fechaCorte()).isBefore(Instant.now().plusSeconds(5));
    }

    @Test
    void traduceLosMovimientosConSignoATipoEImportePositivo() {
        List<MovimientoBancario> movimientos = adaptador().consultarMovimientos("2200456789");

        assertThat(movimientos).hasSize(10);
        MovimientoBancario nomina = movimientos.get(0);
        assertThat(nomina.idExterno()).isEqualTo("A-20261201-001");
        assertThat(nomina.tipo()).isEqualTo(TipoMovimiento.CREDITO);
        assertThat(nomina.importe()).isEqualTo(Dinero.usd("1450.00"));
        assertThat(nomina.fecha()).isEqualTo(Instant.parse("2026-12-01T14:05:00Z"));

        MovimientoBancario atipico = movimientos.stream()
                .filter(m -> m.idExterno().equals("A-20261214-009")).findFirst().orElseThrow();
        assertThat(atipico.tipo()).isEqualTo(TipoMovimiento.DEBITO);
        assertThat(atipico.importe()).isEqualTo(Dinero.usd("1850.00"));
        assertThat(atipico.comercio()).isEqualTo("Tecno Import");
        assertThat(movimientos).allSatisfy(m -> assertThat(m.importe().monto()).isPositive());
    }

    @Test
    void reutilizaElTokenEntreConsultas() {
        AdaptadorBancoA adaptador = adaptador();
        adaptador.consultarSaldo("2200456789");
        adaptador.consultarMovimientos("2200456789");

        banco.verify(1, postRequestedFor(urlEqualTo("/oauth/token")));
    }

    @Test
    void cuentaInexistenteSeTraduceAlErrorDelDominio() {
        assertThatThrownBy(() -> adaptador().consultarSaldo("9999999999"))
                .isInstanceOf(CuentaNoEncontradaEnBancoException.class);
    }

    @Test
    void credencialesIncorrectasSeTraducenAlErrorDelDominio() {
        AdaptadorBancoA adaptador = new AdaptadorBancoA(
                new PropiedadesBancos(java.time.Duration.ofSeconds(2), java.time.Duration.ofSeconds(5),
                        new PropiedadesBancos.BancoA(banco.baseUrl(), "fintech-multicuenta", "clave-equivocada"),
                        new PropiedadesBancos.BancoB(banco.baseUrl(), "x"),
                        new PropiedadesBancos.BancoC(banco.baseUrl(), "x", "x")),
                RestClient.builder());

        assertThatThrownBy(() -> adaptador.consultarSaldo("2200456789"))
                .isInstanceOf(CredencialesBancoRechazadasException.class);
    }

    @Test
    void bancoQueNoRespondeATiempoSeTraduceABancoNoDisponible() {
        banco.stubFor(any(urlPathMatching("/api/v2/.*")).atPriority(1)
                .willReturn(aResponse().withStatus(200).withFixedDelay(2500)));

        assertThatThrownBy(() -> adaptador().consultarSaldo("2200456789"))
                .isInstanceOf(BancoNoDisponibleException.class);
    }

    @Test
    void errorInternoDelBancoSeTraduceABancoNoDisponible() {
        banco.stubFor(any(urlPathMatching("/api/v2/.*")).atPriority(1)
                .willReturn(aResponse().withStatus(503).withBody("Servicio no disponible")));

        assertThatThrownBy(() -> adaptador().consultarMovimientos("2200456789"))
                .isInstanceOf(BancoNoDisponibleException.class)
                .hasMessageContaining("503");
    }
}
