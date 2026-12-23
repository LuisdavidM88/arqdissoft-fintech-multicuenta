package ec.udla.fintech.cuentas.seguridad;

/** Vault no respondió o no aceptó la identidad del servicio: por ahora no se puede cifrar ni descifrar. */
public class GestorClavesNoDisponibleException extends RuntimeException {

    public GestorClavesNoDisponibleException(String mensaje, Throwable causa) {
        super(mensaje, causa);
    }
}
