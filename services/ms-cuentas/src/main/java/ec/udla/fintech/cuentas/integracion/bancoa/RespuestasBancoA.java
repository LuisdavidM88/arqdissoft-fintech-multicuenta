package ec.udla.fintech.cuentas.integracion.bancoa;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.math.BigDecimal;
import java.util.List;

/** Estructuras JSON tal como las entrega el banco A. Solo se usan dentro de su adaptador. */
final class RespuestasBancoA {

    private RespuestasBancoA() {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Token(
            @JsonProperty("access_token") String accessToken,
            @JsonProperty("token_type") String tokenType,
            @JsonProperty("expires_in") Long expiresIn) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Saldo(
            String accountNumber,
            String accountType,
            String currency,
            BigDecimal availableBalance,
            BigDecimal ledgerBalance,
            String asOf) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record PaginaMovimientos(String accountNumber, List<Movimiento> items, Integer page, Integer totalItems) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Movimiento(
            String txnId,
            String bookingDate,
            BigDecimal amount,
            String currency,
            String description,
            Comercio merchant) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Comercio(String name, String mcc) {
    }
}
