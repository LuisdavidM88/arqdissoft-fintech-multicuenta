package ec.udla.fintech.cuentas.integracion;

import com.github.tomakehurst.wiremock.WireMockServer;
import ec.udla.fintech.cuentas.dominio.BancoId;
import ec.udla.fintech.cuentas.dominio.CredencialesBancoRechazadasException;
import ec.udla.fintech.cuentas.dominio.CuentaNoEncontradaEnBancoException;
import ec.udla.fintech.cuentas.dominio.Dinero;
import ec.udla.fintech.cuentas.dominio.MovimientoBancario;
import ec.udla.fintech.cuentas.dominio.RespuestaBancoInvalidaException;
import ec.udla.fintech.cuentas.dominio.SaldoBancario;
import ec.udla.fintech.cuentas.dominio.TipoMovimiento;
import ec.udla.fintech.cuentas.integracion.bancoc.AdaptadorBancoC;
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

class AdaptadorBancoCTest {

    private static WireMockServer banco;

    @BeforeAll
    static void iniciar() {
        banco = BancoSimulado.iniciar("banco-c");
    }

    @AfterAll
    static void detener() {
        banco.stop();
    }

    @AfterEach
    void restaurar() {
        banco.resetToDefaultMappings();
    }

    private AdaptadorBancoC adaptador() {
        return new AdaptadorBancoC(BancoSimulado.propiedadesUnBanco(banco.baseUrl()), RestClient.builder());
    }

    @Test
    void tomaElSaldoDeLaUltimaFilaDelExtracto() {
        SaldoBancario saldo = adaptador().consultarSaldo("7788001122");

        assertThat(saldo.banco()).isEqualTo(BancoId.BANCO_C);
        assertThat(saldo.tipoCuenta()).isNull();
        assertThat(saldo.disponible()).isEqualTo(Dinero.usd("712.91"));
        assertThat(saldo.fechaCorte()).isEqualTo(Instant.parse("2026-12-16T05:00:00Z"));
    }

    @Test
    void omiteLaFilaDeSaldoAnteriorYTraduceDebitosYCreditos() {
        List<MovimientoBancario> movimientos = adaptador().consultarMovimientos("7788001122");

        assertThat(movimientos).hasSize(7);
        assertThat(movimientos).extracting(MovimientoBancario::descripcion).doesNotContain("SALDO ANTERIOR");
        assertThat(movimientos).filteredOn(m -> m.tipo() == TipoMovimiento.CREDITO)
                .singleElement()
                .satisfies(m -> {
                    assertThat(m.descripcion()).isEqualTo("DEPOSITO EN EFECTIVO");
                    assertThat(m.importe()).isEqualTo(Dinero.usd("150.00"));
                });
        assertThat(movimientos).extracting(MovimientoBancario::idExterno).doesNotHaveDuplicates()
                .allMatch(id -> id.startsWith("C-") && id.length() == 26);
    }

    @Test
    void generaElMismoIdentificadorEnCadaDescarga() {
        List<String> primera = adaptador().consultarMovimientos("7788001122").stream().map(MovimientoBancario::idExterno).toList();
        List<String> segunda = adaptador().consultarMovimientos("7788001122").stream().map(MovimientoBancario::idExterno).toList();

        assertThat(segunda).isEqualTo(primera);
    }

    @Test
    void cuentaSinExtractoSeTraduceACuentaNoEncontrada() {
        assertThatThrownBy(() -> adaptador().consultarSaldo("0000000000"))
                .isInstanceOf(CuentaNoEncontradaEnBancoException.class);
    }

    @Test
    void credencialesIncorrectasSeTraducenACredencialesRechazadas() {
        AdaptadorBancoC adaptador = new AdaptadorBancoC(new PropiedadesBancos(Duration.ofSeconds(2), Duration.ofSeconds(1),
                new PropiedadesBancos.BancoA(banco.baseUrl(), "x", "x"),
                new PropiedadesBancos.BancoB(banco.baseUrl(), "x"),
                new PropiedadesBancos.BancoC(banco.baseUrl(), "fintech", "clave-equivocada")), RestClient.builder());

        assertThatThrownBy(() -> adaptador.consultarSaldo("7788001122"))
                .isInstanceOf(CredencialesBancoRechazadasException.class);
    }

    @Test
    void extractoMalFormadoSeTraduceARespuestaInvalida() {
        banco.stubFor(any(urlPathMatching("/extractos/.*")).atPriority(1).willReturn(aResponse().withStatus(200)
                .withHeader("Content-Type", "text/csv")
                .withBody("fecha;descripcion;debito;credito;saldo\n32-13-2026;COMPRA;1,00;;10,00\n")));

        assertThatThrownBy(() -> adaptador().consultarMovimientos("7788001122"))
                .isInstanceOf(RespuestaBancoInvalidaException.class);
    }
}
