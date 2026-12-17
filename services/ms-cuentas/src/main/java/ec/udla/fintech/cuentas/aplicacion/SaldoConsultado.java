package ec.udla.fintech.cuentas.aplicacion;

import ec.udla.fintech.cuentas.dominio.Dinero;

import java.time.Instant;

/**
 * @param origen detalle para registros y pruebas: BANCO, REDIS o RESPALDO (último saldo en PostgreSQL)
 */
public record SaldoConsultado(Dinero saldo, FuenteSaldo fuente, boolean esReciente, Instant obtenidoEn, String origen) {
}
