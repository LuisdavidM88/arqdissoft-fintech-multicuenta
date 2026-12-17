package ec.udla.fintech.cuentas.seguridad;

import org.junit.jupiter.api.Test;

import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ProtectorAesGcmTest {

    private static final String CLAVE_CIFRADO = "dv56VYAXpoQvESCsqSrUve6GrjFbgbDejAAQ43Rphvs=";
    private static final String CLAVE_HUELLA = "S59ypEQXkc/OEZux2179kqmX4I6uaD2LO33hj+121GI=";

    private final ProtectorAesGcm protector = new ProtectorAesGcm(CLAVE_CIFRADO, CLAVE_HUELLA);

    @Test
    void cifraYDescifraSinGuardarElNumeroEnClaro() {
        String cifrado = protector.cifrar("2200456789");

        assertThat(cifrado).startsWith("v1:").doesNotContain("2200456789");
        assertThat(protector.descifrar(cifrado)).isEqualTo("2200456789");
    }

    @Test
    void elMismoNumeroSeCifraDistintoCadaVez() {
        assertThat(protector.cifrar("2200456789")).isNotEqualTo(protector.cifrar("2200456789"));
    }

    @Test
    void laHuellaEsEstableYNoRevelaElNumero() {
        assertThat(protector.huella("2200456789"))
                .isEqualTo(protector.huella("2200456789"))
                .isNotEqualTo(protector.huella("2200456780"))
                .hasSize(64)
                .doesNotContain("2200456789");
    }

    @Test
    void detectaUnValorCifradoAlterado() {
        String cifrado = protector.cifrar("2200456789");
        byte[] bytes = Base64.getDecoder().decode(cifrado.substring(3));
        bytes[bytes.length - 1] ^= 0x01;
        String alterado = "v1:" + Base64.getEncoder().encodeToString(bytes);

        assertThatThrownBy(() -> protector.descifrar(alterado)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void enmascaraDejandoSoloLosUltimosCuatroDigitos() {
        assertThat(ProtectorNumeroCuenta.enmascarar("2200456789")).isEqualTo("****6789");
    }

    @Test
    void rechazaClavesQueNoSonDe256Bits() {
        assertThatThrownBy(() -> new ProtectorAesGcm("YWJj", CLAVE_HUELLA)).isInstanceOf(IllegalArgumentException.class);
    }
}
