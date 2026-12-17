package ec.udla.fintech.consentimiento.aplicacion;

/** El estado actual impide la operación (409). El código va tal cual en la respuesta de error. */
public class ConflictoException extends RuntimeException {

    private final String codigo;

    public ConflictoException(String codigo, String mensaje) {
        super(mensaje);
        this.codigo = codigo;
    }

    public String getCodigo() {
        return codigo;
    }
}
