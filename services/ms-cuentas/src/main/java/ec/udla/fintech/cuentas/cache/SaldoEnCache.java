package ec.udla.fintech.cuentas.cache;

import ec.udla.fintech.cuentas.dominio.Dinero;

import java.time.Instant;

public record SaldoEnCache(Dinero saldo, Instant obtenidoEn) {
}
