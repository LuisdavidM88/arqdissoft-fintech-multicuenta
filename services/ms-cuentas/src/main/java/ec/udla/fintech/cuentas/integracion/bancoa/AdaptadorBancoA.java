package ec.udla.fintech.cuentas.integracion.bancoa;

import ec.udla.fintech.cuentas.dominio.BancoId;
import ec.udla.fintech.cuentas.dominio.CredencialesBancoRechazadasException;
import ec.udla.fintech.cuentas.dominio.Dinero;
import ec.udla.fintech.cuentas.dominio.MovimientoBancario;
import ec.udla.fintech.cuentas.dominio.SaldoBancario;
import ec.udla.fintech.cuentas.dominio.TipoCuenta;
import ec.udla.fintech.cuentas.dominio.TipoMovimiento;
import ec.udla.fintech.cuentas.integracion.AdaptadorBancoHttp;
import ec.udla.fintech.cuentas.integracion.PropiedadesBancos;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.function.Supplier;

/**
 * Banco A: API REST en JSON protegida con OAuth2 (credenciales de cliente). El token se pide una vez y
 * se reutiliza hasta poco antes de que venza.
 */
@Component
public class AdaptadorBancoA extends AdaptadorBancoHttp {

    private static final Duration MARGEN_VENCIMIENTO = Duration.ofSeconds(30);

    private final RestClient cliente;
    private final PropiedadesBancos.BancoA configuracion;
    private TokenVigente token;

    public AdaptadorBancoA(PropiedadesBancos propiedades, RestClient.Builder builder) {
        this.configuracion = propiedades.a();
        this.cliente = crearCliente(builder, configuracion.url(), propiedades);
    }

    @Override
    public BancoId banco() {
        return BancoId.BANCO_A;
    }

    @Override
    public SaldoBancario consultarSaldo(String numeroCuenta) {
        RespuestasBancoA.Saldo saldo = conToken("Consulta de saldo", () -> cliente.get()
                .uri("/api/v2/accounts/{numero}/balance", numeroCuenta)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token())
                .retrieve()
                .body(RespuestasBancoA.Saldo.class));
        if (saldo == null || saldo.availableBalance() == null || saldo.currency() == null) {
            throw respuestaInvalida("El banco A devolvió un saldo incompleto", null);
        }
        return new SaldoBancario(
                BancoId.BANCO_A,
                TipoCuenta.desdeBanco(saldo.accountType()),
                new Dinero(saldo.availableBalance(), saldo.currency()),
                new Dinero(saldo.ledgerBalance() != null ? saldo.ledgerBalance() : saldo.availableBalance(), saldo.currency()),
                fecha(saldo.asOf()));
    }

    @Override
    public List<MovimientoBancario> consultarMovimientos(String numeroCuenta) {
        RespuestasBancoA.PaginaMovimientos pagina = conToken("Consulta de movimientos", () -> cliente.get()
                .uri("/api/v2/accounts/{numero}/transactions", numeroCuenta)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token())
                .retrieve()
                .body(RespuestasBancoA.PaginaMovimientos.class));
        if (pagina == null || pagina.items() == null) {
            throw respuestaInvalida("El banco A devolvió una página de movimientos vacía", null);
        }
        return pagina.items().stream().map(this::traducir).toList();
    }

    private MovimientoBancario traducir(RespuestasBancoA.Movimiento m) {
        if (m.txnId() == null || m.amount() == null || m.currency() == null) {
            throw respuestaInvalida("Movimiento del banco A incompleto", null);
        }
        TipoMovimiento tipo = m.amount().signum() < 0 ? TipoMovimiento.DEBITO : TipoMovimiento.CREDITO;
        return new MovimientoBancario(
                m.txnId(),
                BancoId.BANCO_A,
                fecha(m.bookingDate()),
                tipo,
                new Dinero(m.amount().abs(), m.currency()),
                m.description(),
                m.merchant() != null ? m.merchant().name() : null);
    }

    private Instant fecha(String texto) {
        try {
            return OffsetDateTime.parse(texto).toInstant();
        } catch (DateTimeParseException | NullPointerException e) {
            throw respuestaInvalida("Fecha no válida del banco A: " + texto, e);
        }
    }

    /** Ejecuta la llamada y, si el banco rechaza el token, lo descarta para pedir uno nuevo la próxima vez. */
    private <T> T conToken(String operacion, Supplier<T> llamada) {
        try {
            return llamar(operacion, llamada);
        } catch (CredencialesBancoRechazadasException e) {
            descartarToken();
            throw e;
        }
    }

    private synchronized String token() {
        if (token == null || !Instant.now().isBefore(token.venceEn())) {
            token = solicitarToken();
        }
        return token.valor();
    }

    private synchronized void descartarToken() {
        token = null;
    }

    private TokenVigente solicitarToken() {
        MultiValueMap<String, String> formulario = new LinkedMultiValueMap<>();
        formulario.add("grant_type", "client_credentials");
        formulario.add("client_id", configuracion.clientId());
        formulario.add("client_secret", configuracion.clientSecret());
        RespuestasBancoA.Token respuesta = llamar("Obtención del token", () -> cliente.post()
                .uri("/oauth/token")
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(formulario)
                .retrieve()
                .body(RespuestasBancoA.Token.class));
        if (respuesta == null || respuesta.accessToken() == null) {
            throw respuestaInvalida("El banco A no entregó un token", null);
        }
        long segundos = respuesta.expiresIn() != null ? respuesta.expiresIn() : 300;
        return new TokenVigente(respuesta.accessToken(), Instant.now().plusSeconds(segundos).minus(MARGEN_VENCIMIENTO));
    }

    private record TokenVigente(String valor, Instant venceEn) {
    }
}
