package ec.udla.fintech.cuentas.seguridad;

/**
 * Protege el número de cuenta (dato personal financiero, LOPDP): se guarda cifrado, se busca por una
 * huella que no permite recuperarlo y se muestra enmascarado.
 */
public interface ProtectorNumeroCuenta {

    String cifrar(String numeroCuenta);

    String descifrar(String numeroCifrado);

    /** Huella determinística (HMAC) para detectar duplicados sin descifrar. */
    String huella(String numeroCuenta);

    static String enmascarar(String numeroCuenta) {
        if (numeroCuenta == null || numeroCuenta.length() < 4) {
            return "****";
        }
        return "****" + numeroCuenta.substring(numeroCuenta.length() - 4);
    }
}
