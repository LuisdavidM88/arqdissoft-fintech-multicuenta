package ec.udla.fintech.cuentas.seguridad;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.core.WireMockConfiguration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Peticiones a Vault y comportamiento ante fallas, con la API de Vault simulada. */
class ProtectorVaultTest {

    private static final String LOGIN = "/v1/auth/approle/login";
    private static final String CIFRAR = "/v1/transit/encrypt/cuentas-numero";
    private static final String DESCIFRAR = "/v1/transit/decrypt/cuentas-numero";
    private static final String HUELLA = "/v1/transit/hmac/cuentas-huella/sha2-256";
    /** 2200456789 en Base64. */
    private static final String NUMERO_BASE64 = "MjIwMDQ1Njc4OQ==";

    private final WireMockServer vault = new WireMockServer(WireMockConfiguration.options().dynamicPort());
    private ClienteVault cliente;
    private ProtectorVault protector;

    @BeforeEach
    void iniciar() {
        vault.start();
        vault.stubFor(post(LOGIN).withRequestBody(equalToJson("{\"role_id\":\"rol\",\"secret_id\":\"secreto\"}"))
                .willReturn(okJson("{\"auth\":{\"client_token\":\"token-1\"}}")));
        cliente = new ClienteVault(new PropiedadesVault(vault.baseUrl(), "rol", "secreto", "cuentas-numero",
                "cuentas-huella", Duration.ofSeconds(1), Duration.ofMillis(500)));
        protector = new ProtectorVault(cliente, "cuentas-numero", "cuentas-huella");
    }

    @AfterEach
    void detener() {
        vault.stop();
    }

    @Test
    void cifraDescifraYCalculaLaHuellaConUnSoloInicioDeSesion() {
        vault.stubFor(post(CIFRAR).withHeader("X-Vault-Token", equalTo("token-1"))
                .withRequestBody(equalToJson("{\"plaintext\":\"" + NUMERO_BASE64 + "\"}"))
                .willReturn(okJson("{\"data\":{\"ciphertext\":\"vault:v1:abc\"}}")));
        vault.stubFor(post(DESCIFRAR).withRequestBody(equalToJson("{\"ciphertext\":\"vault:v1:abc\"}"))
                .willReturn(okJson("{\"data\":{\"plaintext\":\"" + NUMERO_BASE64 + "\"}}")));
        vault.stubFor(post(HUELLA)
                .withRequestBody(equalToJson("{\"input\":\"" + NUMERO_BASE64 + "\",\"key_version\":1}"))
                .willReturn(okJson("{\"data\":{\"hmac\":\"vault:v1:huella\"}}")));

        assertThat(protector.cifrar("2200456789")).isEqualTo("vault:v1:abc");
        assertThat(protector.descifrar("vault:v1:abc")).isEqualTo("2200456789");
        assertThat(protector.huella("2200456789")).isEqualTo("vault:v1:huella");
        vault.verify(1, postRequestedFor(urlEqualTo(LOGIN)));
    }

    @Test
    void siElTokenVencioSeIdentificaDeNuevoYRepiteLaOperacion() {
        vault.stubFor(post(CIFRAR).withHeader("X-Vault-Token", equalTo("token-1"))
                .willReturn(okJson("{\"data\":{\"ciphertext\":\"vault:v1:abc\"}}")));
        protector.cifrar("2200456789");
        vault.stubFor(post(CIFRAR).withHeader("X-Vault-Token", equalTo("token-1")).willReturn(aResponse().withStatus(403)));
        vault.stubFor(post(CIFRAR).withHeader("X-Vault-Token", equalTo("token-2"))
                .willReturn(okJson("{\"data\":{\"ciphertext\":\"vault:v1:def\"}}")));
        vault.stubFor(post(LOGIN).willReturn(okJson("{\"auth\":{\"client_token\":\"token-2\"}}")));

        assertThat(protector.cifrar("2200456789")).isEqualTo("vault:v1:def");
        vault.verify(2, postRequestedFor(urlEqualTo(LOGIN)));
    }

    @Test
    void vaultBloqueadoLentoOApagadoSeTraduceAGestorNoDisponible() {
        vault.stubFor(get("/v1/sys/health").willReturn(aResponse().withStatus(503)));
        vault.stubFor(post(CIFRAR).willReturn(aResponse().withStatus(503)));
        assertThatThrownBy(() -> protector.cifrar("2200456789")).isInstanceOf(GestorClavesNoDisponibleException.class);
        assertThat(cliente.disponible()).isFalse();

        vault.stubFor(post(CIFRAR).willReturn(okJson("{}").withFixedDelay(1500)));
        assertThatThrownBy(() -> protector.cifrar("2200456789")).isInstanceOf(GestorClavesNoDisponibleException.class);

        vault.stop();
        assertThatThrownBy(() -> protector.cifrar("2200456789")).isInstanceOf(GestorClavesNoDisponibleException.class);
        assertThat(cliente.disponible()).isFalse();
    }

    @Test
    void unaIdentidadRechazadaNoSeReintentaSinFin() {
        vault.stubFor(post(CIFRAR).willReturn(aResponse().withStatus(403)));

        assertThatThrownBy(() -> protector.cifrar("2200456789")).isInstanceOf(GestorClavesNoDisponibleException.class);
        vault.verify(2, postRequestedFor(urlEqualTo(CIFRAR)));
    }

    @Test
    void unaCredencialNoRegistradaEsGestorNoDisponibleYNoUnValorInvalido() {
        vault.stubFor(post(LOGIN).willReturn(aResponse().withStatus(400)));

        assertThatThrownBy(() -> protector.cifrar("2200456789")).isInstanceOf(GestorClavesNoDisponibleException.class)
                .hasMessageContaining("identidad");
    }

    @Test
    void unValorAlteradoSeRechaza() {
        vault.stubFor(post(DESCIFRAR).willReturn(aResponse().withStatus(400)));

        assertThatThrownBy(() -> protector.descifrar("vault:v1:alterado")).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void enmascaraDejandoSoloLosUltimosCuatroDigitos() {
        assertThat(ProtectorNumeroCuenta.enmascarar("2200456789")).isEqualTo("****6789");
        assertThat(ProtectorNumeroCuenta.enmascarar("12")).isEqualTo("****");
    }
}
