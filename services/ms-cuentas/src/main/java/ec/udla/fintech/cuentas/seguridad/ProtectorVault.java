package ec.udla.fintech.cuentas.seguridad;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;

/**
 * Protege el número de cuenta con el motor Transit de Vault: AES-256-GCM para cifrar y HMAC-SHA256 para la huella,
 * con claves distintas que nunca salen de Vault. El valor guardado indica la versión de la clave
 * ("vault:v1:..."), así que rotarla no impide leer lo que ya estaba cifrado.
 */
public class ProtectorVault implements ProtectorNumeroCuenta {

    /** La huella siempre usa la versión 1: si cambiara, no se detectaría una cuenta ya vinculada. */
    private static final int VERSION_HUELLA = 1;

    private final ClienteVault vault;
    private final String claveNumero;
    private final String claveHuella;

    public ProtectorVault(ClienteVault vault, String claveNumero, String claveHuella) {
        this.vault = vault;
        this.claveNumero = claveNumero;
        this.claveHuella = claveHuella;
    }

    @Override
    public String cifrar(String numeroCuenta) {
        return texto("encrypt/" + claveNumero, Map.of("plaintext", base64(numeroCuenta)), "ciphertext");
    }

    @Override
    public String descifrar(String numeroCifrado) {
        String claro = texto("decrypt/" + claveNumero, Map.of("ciphertext", numeroCifrado), "plaintext");
        return new String(Base64.getDecoder().decode(claro), StandardCharsets.UTF_8);
    }

    @Override
    public String huella(String numeroCuenta) {
        return texto("hmac/" + claveHuella + "/sha2-256",
                Map.of("input", base64(numeroCuenta), "key_version", VERSION_HUELLA), "hmac");
    }

    private String texto(String operacion, Map<String, ?> cuerpo, String campo) {
        String valor = vault.transit(operacion, cuerpo).path(campo).asText();
        if (valor.isBlank()) {
            throw new GestorClavesNoDisponibleException("Vault respondió sin el campo " + campo, null);
        }
        return valor;
    }

    private static String base64(String valor) {
        return Base64.getEncoder().encodeToString(valor.getBytes(StandardCharsets.UTF_8));
    }
}
