package ec.udla.fintech.cuentas.seguridad;

import ec.udla.fintech.cuentas.aplicacion.ServicioCuentas;
import ec.udla.fintech.cuentas.dominio.BancoId;
import ec.udla.fintech.cuentas.persistencia.CuentaVinculada;
import ec.udla.fintech.cuentas.soporte.PruebaIntegracionBase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** El número de cuenta protegido con un Vault real y la política de infra/vault. */
class VaultIntegracionTest extends PruebaIntegracionBase {

    @Autowired
    private ServicioCuentas servicio;

    @Autowired
    private ProtectorNumeroCuenta protector;

    @Autowired
    private ClienteVault vault;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void enLaBaseSoloQuedaElNumeroCifradoPorVault() {
        CuentaVinculada cuenta = servicio.vincular(autorizado(BancoId.BANCO_A), BancoId.BANCO_A, "2200456789", null);

        Map<String, Object> fila = jdbc.queryForMap("select * from cuenta_vinculada where id = ?", cuenta.getId());

        assertThat(fila.get("numero_cifrado").toString()).startsWith("vault:v").doesNotContain("2200456789");
        assertThat(fila.get("numero_huella").toString()).startsWith("vault:v1:");
        assertThat(fila.get("numero_enmascarado")).isEqualTo("****6789");
        assertThat(protector.descifrar(fila.get("numero_cifrado").toString())).isEqualTo("2200456789");
    }

    @Test
    void elMismoNumeroSeCifraDistintoCadaVezPeroTieneLaMismaHuella() {
        assertThat(protector.cifrar("0457812390")).isNotEqualTo(protector.cifrar("0457812390"));
        assertThat(protector.huella("0457812390")).isEqualTo(protector.huella("0457812390"))
                .isNotEqualTo(protector.huella("0457812391"));
    }

    @Test
    void unValorAlteradoNoSeDescifra() {
        String cifrado = protector.cifrar("7788001122");
        char ultimo = cifrado.charAt(20);
        String alterado = cifrado.substring(0, 20) + (ultimo == 'A' ? 'B' : 'A') + cifrado.substring(21);

        assertThatThrownBy(() -> protector.descifrar(alterado)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void elServicioNoPuedeRotarLaClaveNiUsarlaParaOtraOperacion() {
        assertThatThrownBy(() -> vault.transit("keys/cuentas-numero/rotate", Map.of()))
                .isInstanceOf(GestorClavesNoDisponibleException.class);
        assertThatThrownBy(() -> vault.transit("encrypt/otra-clave", Map.of("plaintext", "YQ==")))
                .isInstanceOf(GestorClavesNoDisponibleException.class);
    }

    @Test
    void alRotarLaClaveLoYaCifradoSeSigueLeyendoYLaHuellaNoCambia() throws Exception {
        String anterior = protector.cifrar("7788001122");
        String huella = protector.huella("7788001122");

        var salida = VAULT.execInContainer("sh", "/vault/arranque/rotar-clave.sh");
        assertThat(salida.getExitCode()).as(salida.getStderr()).isZero();

        String nuevo = protector.cifrar("7788001122");
        assertThat(nuevo.substring(0, 9)).isNotEqualTo(anterior.substring(0, 9));
        assertThat(protector.descifrar(anterior)).isEqualTo("7788001122");
        assertThat(protector.descifrar(nuevo)).isEqualTo("7788001122");
        assertThat(protector.huella("7788001122")).isEqualTo(huella);
    }
}
