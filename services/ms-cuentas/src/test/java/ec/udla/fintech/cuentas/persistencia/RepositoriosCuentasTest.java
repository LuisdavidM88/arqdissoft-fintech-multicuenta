package ec.udla.fintech.cuentas.persistencia;

import ec.udla.fintech.cuentas.dominio.BancoId;
import ec.udla.fintech.cuentas.dominio.Dinero;
import ec.udla.fintech.cuentas.dominio.MovimientoBancario;
import ec.udla.fintech.cuentas.dominio.SaldoBancario;
import ec.udla.fintech.cuentas.dominio.TipoCuenta;
import ec.udla.fintech.cuentas.dominio.TipoMovimiento;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Prueba los repositorios contra PostgreSQL 17 real (Testcontainers) con el esquema de Flyway. */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Testcontainers
class RepositoriosCuentasTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17-alpine");

    private static final Instant AHORA = Instant.parse("2026-12-17T15:00:00Z");

    @Autowired
    private CuentaVinculadaRepositorio cuentas;

    @Autowired
    private MovimientoRegistradoRepositorio movimientos;

    private CuentaVinculada cuenta(UUID titular, String huella) {
        CuentaVinculada cuenta = CuentaVinculada.nueva(titular, BancoId.BANCO_A, TipoCuenta.AHORROS,
                "v1:cifrado", huella, "****6789", "Ahorros sueldo", AHORA);
        cuenta.registrarSaldo(new SaldoBancario(BancoId.BANCO_A, TipoCuenta.AHORROS, Dinero.usd("1380.77"),
                Dinero.usd("1380.77"), AHORA), AHORA);
        return cuenta;
    }

    private MovimientoBancario movimiento(String id, TipoMovimiento tipo, String monto, Instant fecha) {
        return new MovimientoBancario(id, BancoId.BANCO_A, fecha, tipo, Dinero.usd(monto), "COMPRA " + id, null);
    }

    @Test
    void guardaYRecuperaUnaCuentaConSuUltimoSaldo() {
        UUID titular = UUID.randomUUID();
        CuentaVinculada guardada = cuentas.saveAndFlush(cuenta(titular, "h1"));

        CuentaVinculada leida = cuentas.findById(guardada.getId()).orElseThrow();
        assertThat(leida.ultimoSaldo()).isEqualTo(Dinero.usd("1380.77"));
        assertThat(leida.getNumeroEnmascarado()).isEqualTo("****6789");
        assertThat(cuentas.findByTitularIdAndEstadoOrderByVinculadaEnAsc(titular, EstadoCuenta.ACTIVA)).hasSize(1);
        assertThat(cuentas.existsByTitularIdAndBancoIdAndNumeroHuellaAndEstado(titular, BancoId.BANCO_A, "h1",
                EstadoCuenta.ACTIVA)).isTrue();
    }

    @Test
    void noPermiteDosCuentasActivasIgualesParaElMismoTitular() {
        UUID titular = UUID.randomUUID();
        cuentas.saveAndFlush(cuenta(titular, "h2"));

        assertThatThrownBy(() -> cuentas.saveAndFlush(cuenta(titular, "h2")))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void permiteVolverAVincularUnaCuentaRevocada() {
        UUID titular = UUID.randomUUID();
        CuentaVinculada revocada = cuenta(titular, "h3");
        revocada.revocar();
        cuentas.saveAndFlush(revocada);

        cuentas.saveAndFlush(cuenta(titular, "h3"));

        assertThat(cuentas.findByTitularIdAndEstadoOrderByVinculadaEnAsc(titular, EstadoCuenta.ACTIVA)).hasSize(1);
    }

    @Test
    void elMismoMovimientoNoSeGuardaDosVecesEnUnaCuenta() {
        CuentaVinculada cuenta = cuentas.saveAndFlush(cuenta(UUID.randomUUID(), "h4"));
        MovimientoBancario compra = movimiento("A-1", TipoMovimiento.DEBITO, "10.00", AHORA);
        movimientos.saveAndFlush(MovimientoRegistrado.desde(cuenta.getId(), compra, AHORA));

        assertThatThrownBy(() -> movimientos.saveAndFlush(MovimientoRegistrado.desde(cuenta.getId(), compra, AHORA)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void indicaQueIdentificadoresYaEstanGuardados() {
        CuentaVinculada cuenta = cuentas.saveAndFlush(cuenta(UUID.randomUUID(), "h5"));
        movimientos.saveAllAndFlush(List.of(
                MovimientoRegistrado.desde(cuenta.getId(), movimiento("A-1", TipoMovimiento.DEBITO, "10.00", AHORA), AHORA),
                MovimientoRegistrado.desde(cuenta.getId(), movimiento("A-2", TipoMovimiento.DEBITO, "20.00", AHORA), AHORA)));

        Set<String> existentes = movimientos.buscarIdsExistentes(cuenta.getId(), List.of("A-1", "A-2", "A-3"));

        assertThat(existentes).containsExactlyInAnyOrder("A-1", "A-2");
    }

    @Test
    void sumaLosDebitosDesdeUnaFechaYOrdenaPorFechaDescendente() {
        CuentaVinculada cuenta = cuentas.saveAndFlush(cuenta(UUID.randomUUID(), "h6"));
        Instant hace40Dias = AHORA.minusSeconds(40L * 24 * 3600);
        Instant hace10Dias = AHORA.minusSeconds(10L * 24 * 3600);
        movimientos.saveAllAndFlush(List.of(
                MovimientoRegistrado.desde(cuenta.getId(), movimiento("A-1", TipoMovimiento.DEBITO, "100.00", hace40Dias), AHORA),
                MovimientoRegistrado.desde(cuenta.getId(), movimiento("A-2", TipoMovimiento.DEBITO, "25.50", hace10Dias), AHORA),
                MovimientoRegistrado.desde(cuenta.getId(), movimiento("A-3", TipoMovimiento.CREDITO, "500.00", hace10Dias.minusSeconds(3600)), AHORA),
                MovimientoRegistrado.desde(cuenta.getId(), movimiento("A-4", TipoMovimiento.DEBITO, "4.50", AHORA), AHORA)));

        BigDecimal ultimos30Dias = movimientos.totalDebitosDesde(cuenta.getId(), AHORA.minusSeconds(30L * 24 * 3600));

        assertThat(ultimos30Dias).isEqualByComparingTo("30.00");
        assertThat(movimientos.totalDebitosDesde(UUID.randomUUID(), AHORA)).isEqualByComparingTo("0");
        assertThat(movimientos.findByCuentaIdOrderByFechaDesc(cuenta.getId(), PageRequest.of(0, 2)))
                .extracting(MovimientoRegistrado::getIdExterno)
                .containsExactly("A-4", "A-2");
    }
}
