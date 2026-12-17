package ec.udla.fintech.cuentas.dominio;

/** Error al hablar con un banco, ya traducido a un caso que el resto del sistema entiende. */
public abstract class IntegracionBancariaException extends RuntimeException {

    private final BancoId banco;

    protected IntegracionBancariaException(BancoId banco, String mensaje, Throwable causa) {
        super(mensaje, causa);
        this.banco = banco;
    }

    public BancoId getBanco() {
        return banco;
    }
}
