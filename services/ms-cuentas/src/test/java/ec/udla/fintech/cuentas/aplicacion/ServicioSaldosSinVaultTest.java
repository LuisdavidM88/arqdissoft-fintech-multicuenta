package ec.udla.fintech.cuentas.aplicacion;

import ec.udla.fintech.cuentas.cache.CacheSaldos;
import ec.udla.fintech.cuentas.dominio.BancoId;
import ec.udla.fintech.cuentas.dominio.Dinero;
import ec.udla.fintech.cuentas.dominio.SaldoBancario;
import ec.udla.fintech.cuentas.dominio.TipoCuenta;
import ec.udla.fintech.cuentas.integracion.SelectorAdaptadorBanco;
import ec.udla.fintech.cuentas.persistencia.CuentaVinculada;
import ec.udla.fintech.cuentas.persistencia.CuentaVinculadaRepositorio;
import ec.udla.fintech.cuentas.seguridad.GestorClavesNoDisponibleException;
import ec.udla.fintech.cuentas.seguridad.ProtectorNumeroCuenta;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ServicioSaldosSinVaultTest {

    private static final Instant AYER = Instant.parse("2026-12-21T15:00:00Z");

    @Test
    void siVaultNoRespondeSeMuestraElUltimoSaldoGuardado() {
        ProtectorNumeroCuenta protector = mock(ProtectorNumeroCuenta.class);
        CacheSaldos cache = mock(CacheSaldos.class);
        ControlConsentimientos consentimientos = mock(ControlConsentimientos.class);
        when(consentimientos.permiteSaldos(any(), any())).thenReturn(true);
        when(cache.leer(any())).thenReturn(Optional.empty());
        when(protector.descifrar(any())).thenThrow(new GestorClavesNoDisponibleException("apagado", null));
        CuentaVinculada cuenta = CuentaVinculada.nueva(UUID.randomUUID(), BancoId.BANCO_A, TipoCuenta.AHORROS,
                "vault:v1:abc", "vault:v1:huella", "****6789", null, AYER);
        cuenta.registrarSaldo(new SaldoBancario(BancoId.BANCO_A, TipoCuenta.AHORROS, Dinero.usd("1380.77"),
                Dinero.usd("1380.77"), AYER), AYER);

        SaldoConsultado saldo = new ServicioSaldos(mock(SelectorAdaptadorBanco.class), protector, cache,
                mock(CuentaVinculadaRepositorio.class), consentimientos, Clock.systemUTC()).consultar(cuenta);

        assertThat(saldo.saldo()).isEqualTo(Dinero.usd("1380.77"));
        assertThat(saldo.fuente()).isEqualTo(FuenteSaldo.CACHE);
    }
}
