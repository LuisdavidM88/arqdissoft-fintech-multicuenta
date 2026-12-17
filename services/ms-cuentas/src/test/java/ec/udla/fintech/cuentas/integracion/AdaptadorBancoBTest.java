package ec.udla.fintech.cuentas.integracion;

import com.github.tomakehurst.wiremock.WireMockServer;
import ec.udla.fintech.cuentas.dominio.BancoId;
import ec.udla.fintech.cuentas.dominio.BancoNoDisponibleException;
import ec.udla.fintech.cuentas.dominio.CredencialesBancoRechazadasException;
import ec.udla.fintech.cuentas.dominio.CuentaNoEncontradaEnBancoException;
import ec.udla.fintech.cuentas.dominio.Dinero;
import ec.udla.fintech.cuentas.dominio.MovimientoBancario;
import ec.udla.fintech.cuentas.dominio.RespuestaBancoInvalidaException;
import ec.udla.fintech.cuentas.dominio.SaldoBancario;
import ec.udla.fintech.cuentas.dominio.TipoCuenta;
import ec.udla.fintech.cuentas.dominio.TipoMovimiento;
import ec.udla.fintech.cuentas.integracion.bancob.AdaptadorBancoB;
import ec.udla.fintech.cuentas.soporte.BancoSimulado;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.any;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathMatching;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AdaptadorBancoBTest {

    private static WireMockServer banco;

    @BeforeAll
    static void iniciar() {
        banco = BancoSimulado.iniciar("banco-b");
    }

    @AfterAll
    static void detener() {
        banco.stop();
    }

    @AfterEach
    void restaurar() {
        banco.resetToDefaultMappings();
    }

    private AdaptadorBancoB adaptador() {
        return new AdaptadorBancoB(BancoSimulado.propiedadesUnBanco(banco.baseUrl()), RestClient.builder());
    }

    @Test
    void traduceElSaldoXmlConDecimalesConComa() {
        SaldoBancario saldo = adaptador().consultarSaldo("0457812390");

        assertThat(saldo.banco()).isEqualTo(BancoId.BANCO_B);
        assertThat(saldo.tipoCuenta()).isEqualTo(TipoCuenta.CORRIENTE);
        assertThat(saldo.disponible()).isEqualTo(Dinero.usd("2164.38"));
        assertThat(saldo.fechaCorte()).isBetween(Instant.now().minus(Duration.ofMinutes(2)), Instant.now().plusSeconds(60));
    }

    @Test
    void traduceLosMovimientosXmlConTipoDebitoCredito() {
        List<MovimientoBancario> movimientos = adaptador().consultarMovimientos("0457812390");

        assertThat(movimientos).hasSize(8);
        MovimientoBancario primero = movimientos.get(0);
        assertThat(primero.idExterno()).isEqualTo("B1201-77");
        assertThat(primero.tipo()).isEqualTo(TipoMovimiento.DEBITO);
        assertThat(primero.importe()).isEqualTo(Dinero.usd("32.48"));
        assertThat(primero.descripcion()).isEqualTo("PAGO CNT INTERNET FIJO");
        // 01/12/2026 10:12 hora de Ecuador = 15:12 UTC
        assertThat(primero.fecha()).isEqualTo(Instant.parse("2026-12-01T15:12:00Z"));
        assertThat(movimientos).filteredOn(m -> m.tipo() == TipoMovimiento.CREDITO)
                .extracting(MovimientoBancario::importe)
                .containsExactly(Dinero.usd("200.00"));
    }

    @Test
    void errorDeNegocioConHttp200SeTraduceACuentaNoEncontrada() {
        assertThatThrownBy(() -> adaptador().consultarSaldo("1111111111"))
                .isInstanceOf(CuentaNoEncontradaEnBancoException.class)
                .hasMessageContaining("Cuenta no registrada");
    }

    @Test
    void claveDeApiIncorrectaSeTraduceACredencialesRechazadas() {
        AdaptadorBancoB adaptador = new AdaptadorBancoB(new PropiedadesBancos(Duration.ofSeconds(2), Duration.ofSeconds(1),
                new PropiedadesBancos.BancoA(banco.baseUrl(), "x", "x"),
                new PropiedadesBancos.BancoB(banco.baseUrl(), "clave-equivocada"),
                new PropiedadesBancos.BancoC(banco.baseUrl(), "x", "x")), RestClient.builder());

        assertThatThrownBy(() -> adaptador.consultarSaldo("0457812390"))
                .isInstanceOf(CredencialesBancoRechazadasException.class);
    }

    @Test
    void rechazaXmlConDoctypeParaEvitarXxe() {
        banco.stubFor(any(urlPathMatching("/bancob/.*")).atPriority(1).willReturn(aResponse().withStatus(200)
                .withHeader("Content-Type", "application/xml")
                .withBody("<?xml version=\"1.0\"?><!DOCTYPE x [<!ENTITY e SYSTEM \"file:///etc/passwd\">]>"
                        + "<ConsultaSaldoRespuesta>&e;</ConsultaSaldoRespuesta>")));

        assertThatThrownBy(() -> adaptador().consultarSaldo("0457812390"))
                .isInstanceOf(RespuestaBancoInvalidaException.class);
    }

    @Test
    void bancoCaidoSeTraduceABancoNoDisponible() {
        banco.stubFor(any(urlPathMatching("/bancob/.*")).atPriority(1)
                .willReturn(aResponse().withStatus(503).withFixedDelay(200)));

        assertThatThrownBy(() -> adaptador().consultarMovimientos("0457812390"))
                .isInstanceOf(BancoNoDisponibleException.class);
    }
}
