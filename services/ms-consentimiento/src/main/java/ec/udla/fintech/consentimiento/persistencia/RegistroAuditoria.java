package ec.udla.fintech.consentimiento.persistencia;

import ec.udla.fintech.consentimiento.dominio.AccionAuditoria;
import ec.udla.fintech.consentimiento.dominio.Finalidad;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import org.springframework.data.domain.Persistable;

import java.time.Instant;
import java.util.UUID;

/** Registro inmutable de un acceso o cambio sobre los datos de un titular. */
@Entity
@Table(name = "registro_auditoria")
public class RegistroAuditoria implements Persistable<UUID> {

    @Id
    private UUID id;

    @Column(name = "titular_id", nullable = false)
    private UUID titularId;

    @Column(name = "actor", nullable = false, length = 80)
    private String actor;

    @Enumerated(EnumType.STRING)
    @Column(name = "accion", nullable = false, length = 12)
    private AccionAuditoria accion;

    @Column(name = "recurso", nullable = false, length = 120)
    private String recurso;

    @Enumerated(EnumType.STRING)
    @Column(name = "finalidad", length = 40)
    private Finalidad finalidad;

    @Column(name = "detalle", length = 300)
    private String detalle;

    @Column(name = "fecha", nullable = false)
    private Instant fecha;

    @Transient
    private boolean nuevo = true;

    protected RegistroAuditoria() {
    }

    public static RegistroAuditoria de(UUID id, UUID titularId, String actor, AccionAuditoria accion, String recurso,
                                       Finalidad finalidad, String detalle, Instant fecha) {
        RegistroAuditoria r = new RegistroAuditoria();
        r.id = id;
        r.titularId = titularId;
        r.actor = actor;
        r.accion = accion;
        r.recurso = recurso;
        r.finalidad = finalidad;
        r.detalle = detalle;
        r.fecha = fecha;
        return r;
    }

    @PostLoad
    @PostPersist
    void marcarGuardado() {
        this.nuevo = false;
    }

    @Override
    public boolean isNew() {
        return nuevo;
    }

    @Override
    public UUID getId() {
        return id;
    }

    public UUID getTitularId() {
        return titularId;
    }

    public String getActor() {
        return actor;
    }

    public AccionAuditoria getAccion() {
        return accion;
    }

    public String getRecurso() {
        return recurso;
    }

    public Finalidad getFinalidad() {
        return finalidad;
    }

    public String getDetalle() {
        return detalle;
    }

    public Instant getFecha() {
        return fecha;
    }
}
