package ec.udla.fintech.consentimiento.persistencia;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/** Usuario pendiente de borrar en Keycloak. */
@Entity
@Table(name = "cuenta_acceso_por_borrar")
public class CuentaAccesoPorBorrar {

    private static final int LARGO_ERROR = 300;

    @Id
    @Column(name = "titular_id")
    private UUID titularId;

    @Column(name = "pedida_en", nullable = false)
    private Instant pedidaEn;

    @Column(name = "intentos", nullable = false)
    private int intentos;

    @Column(name = "ultimo_error", length = LARGO_ERROR)
    private String ultimoError;

    protected CuentaAccesoPorBorrar() {
    }

    public static CuentaAccesoPorBorrar de(UUID titularId, Instant ahora) {
        CuentaAccesoPorBorrar c = new CuentaAccesoPorBorrar();
        c.titularId = titularId;
        c.pedidaEn = ahora;
        return c;
    }

    public void registrarFallo(String error) {
        this.intentos++;
        this.ultimoError = error == null || error.length() <= LARGO_ERROR ? error : error.substring(0, LARGO_ERROR);
    }

    public UUID getTitularId() {
        return titularId;
    }

    public int getIntentos() {
        return intentos;
    }
}
