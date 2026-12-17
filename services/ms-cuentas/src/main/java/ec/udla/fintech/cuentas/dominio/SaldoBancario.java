package ec.udla.fintech.cuentas.dominio;

import java.time.Instant;

/**
 * Saldo de una cuenta en el modelo común, sin importar el formato del banco.
 *
 * @param tipoCuenta puede ser null cuando el banco no informa el tipo (el banco C no lo hace)
 */
public record SaldoBancario(
        BancoId banco,
        TipoCuenta tipoCuenta,
        Dinero disponible,
        Dinero contable,
        Instant fechaCorte) {
}
