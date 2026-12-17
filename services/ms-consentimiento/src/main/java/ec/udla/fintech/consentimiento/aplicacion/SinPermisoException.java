package ec.udla.fintech.consentimiento.aplicacion;

/** El rol del usuario no permite la operación (403). */
public class SinPermisoException extends RuntimeException {

    public SinPermisoException(String mensaje) {
        super(mensaje);
    }
}
