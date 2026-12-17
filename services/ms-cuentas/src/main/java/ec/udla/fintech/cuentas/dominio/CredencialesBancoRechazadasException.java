package ec.udla.fintech.cuentas.dominio;

/** El banco rechazó las credenciales de la plataforma (token, clave de API o usuario). */
public class CredencialesBancoRechazadasException extends IntegracionBancariaException {

    public CredencialesBancoRechazadasException(BancoId banco, String mensaje) {
        super(banco, mensaje, null);
    }
}
