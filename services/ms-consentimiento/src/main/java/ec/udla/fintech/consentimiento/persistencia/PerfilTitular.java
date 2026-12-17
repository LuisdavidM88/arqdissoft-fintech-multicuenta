package ec.udla.fintech.consentimiento.persistencia;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Instant;
import java.util.UUID;

/** Datos personales de contacto del titular. */
@Entity
@Table(name = "perfil_titular")
public class PerfilTitular {

    @Id
    @Column(name = "titular_id")
    private UUID titularId;

    @Column(name = "nombre", length = 80)
    private String nombre;

    @Column(name = "correo", length = 120)
    private String correo;

    @Column(name = "telefono", length = 16)
    private String telefono;

    @Column(name = "creado_en", nullable = false)
    private Instant creadoEn;

    @Column(name = "actualizado_en", nullable = false)
    private Instant actualizadoEn;

    @Version
    private Long version;

    protected PerfilTitular() {
    }

    public static PerfilTitular nuevo(UUID titularId, Instant ahora) {
        PerfilTitular p = new PerfilTitular();
        p.titularId = titularId;
        p.creadoEn = ahora;
        p.actualizadoEn = ahora;
        return p;
    }

    /** Derecho de rectificación: solo cambia los campos enviados. */
    public void rectificar(String nombre, String correo, String telefono, Instant ahora) {
        if (nombre != null) {
            this.nombre = nombre.trim();
        }
        if (correo != null) {
            this.correo = correo.trim().toLowerCase();
        }
        if (telefono != null) {
            this.telefono = telefono.trim();
        }
        this.actualizadoEn = ahora;
    }

    /** Solicitud de eliminación atendida: se borran los datos de contacto; el identificador queda para la auditoría. */
    public void anonimizar(Instant ahora) {
        this.nombre = null;
        this.correo = null;
        this.telefono = null;
        this.actualizadoEn = ahora;
    }

    public UUID getTitularId() {
        return titularId;
    }

    public String getNombre() {
        return nombre;
    }

    public String getCorreo() {
        return correo;
    }

    public String getTelefono() {
        return telefono;
    }
}
