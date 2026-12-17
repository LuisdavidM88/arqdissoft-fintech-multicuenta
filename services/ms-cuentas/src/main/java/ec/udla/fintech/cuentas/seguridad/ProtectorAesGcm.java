package ec.udla.fintech.cuentas.seguridad;

import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;

/**
 * Cifrado AES-256-GCM (confidencialidad e integridad) con un vector aleatorio por valor, y huella
 * HMAC-SHA256 con una clave distinta. Formato guardado: "v1:" + Base64(vector || texto cifrado).
 * En el despliegue las claves vienen de un gestor de secretos; aquí se reciben ya decodificables.
 */
public class ProtectorAesGcm implements ProtectorNumeroCuenta {

    private static final String PREFIJO = "v1:";
    private static final int LARGO_VECTOR = 12;
    private static final int LARGO_ETIQUETA_BITS = 128;

    private final SecretKeySpec claveCifrado;
    private final SecretKeySpec claveHuella;
    private final SecureRandom azar = new SecureRandom();

    public ProtectorAesGcm(String claveCifradoBase64, String claveHuellaBase64) {
        byte[] cifrado = Base64.getDecoder().decode(claveCifradoBase64);
        byte[] huella = Base64.getDecoder().decode(claveHuellaBase64);
        if (cifrado.length != 32 || huella.length != 32) {
            throw new IllegalArgumentException("Las claves deben tener 32 bytes (256 bits)");
        }
        this.claveCifrado = new SecretKeySpec(cifrado, "AES");
        this.claveHuella = new SecretKeySpec(huella, "HmacSHA256");
    }

    @Override
    public String cifrar(String numeroCuenta) {
        try {
            byte[] vector = new byte[LARGO_VECTOR];
            azar.nextBytes(vector);
            Cipher cifrador = Cipher.getInstance("AES/GCM/NoPadding");
            cifrador.init(Cipher.ENCRYPT_MODE, claveCifrado, new GCMParameterSpec(LARGO_ETIQUETA_BITS, vector));
            byte[] cifrado = cifrador.doFinal(numeroCuenta.getBytes(StandardCharsets.UTF_8));
            byte[] juntos = ByteBuffer.allocate(vector.length + cifrado.length).put(vector).put(cifrado).array();
            return PREFIJO + Base64.getEncoder().encodeToString(juntos);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("No se pudo cifrar el número de cuenta", e);
        }
    }

    @Override
    public String descifrar(String numeroCifrado) {
        if (numeroCifrado == null || !numeroCifrado.startsWith(PREFIJO)) {
            throw new IllegalArgumentException("Formato de valor cifrado desconocido");
        }
        try {
            byte[] juntos = Base64.getDecoder().decode(numeroCifrado.substring(PREFIJO.length()));
            Cipher cifrador = Cipher.getInstance("AES/GCM/NoPadding");
            cifrador.init(Cipher.DECRYPT_MODE, claveCifrado, new GCMParameterSpec(LARGO_ETIQUETA_BITS, juntos, 0, LARGO_VECTOR));
            byte[] claro = cifrador.doFinal(juntos, LARGO_VECTOR, juntos.length - LARGO_VECTOR);
            return new String(claro, StandardCharsets.UTF_8);
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            throw new IllegalStateException("El valor cifrado no es válido o fue alterado", e);
        }
    }

    @Override
    public String huella(String numeroCuenta) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(claveHuella);
            return HexFormat.of().formatHex(mac.doFinal(numeroCuenta.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("No se pudo calcular la huella", e);
        }
    }
}
