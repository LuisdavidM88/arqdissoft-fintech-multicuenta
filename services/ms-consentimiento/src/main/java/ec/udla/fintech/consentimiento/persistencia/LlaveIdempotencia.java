package ec.udla.fintech.consentimiento.persistencia;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import org.springframework.data.domain.Persistable;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;

/** Relaciona una cabecera Idempotency-Key con el recurso que creó la primera petición. */
@Entity
@Table(name = "llave_idempotencia")
public class LlaveIdempotencia implements Persistable<UUID> {

    @Id
    private UUID id;

    @Column(name = "recurso_id", nullable = false)
    private UUID recursoId;

    @Column(name = "creada_en", nullable = false)
    private Instant creadaEn;

    @Transient
    private boolean nueva = true;

    protected LlaveIdempotencia() {
    }

    /** La llave vale solo para el mismo titular y la misma operación. */
    public static UUID identificador(UUID titularId, String operacion, UUID llave) {
        return UUID.nameUUIDFromBytes((titularId + "|" + operacion + "|" + llave).getBytes(StandardCharsets.UTF_8));
    }

    public static LlaveIdempotencia de(UUID id, UUID recursoId, Instant ahora) {
        LlaveIdempotencia l = new LlaveIdempotencia();
        l.id = id;
        l.recursoId = recursoId;
        l.creadaEn = ahora;
        return l;
    }

    @PostLoad
    @PostPersist
    void marcarGuardada() {
        this.nueva = false;
    }

    @Override
    public boolean isNew() {
        return nueva;
    }

    @Override
    public UUID getId() {
        return id;
    }

    public UUID getRecursoId() {
        return recursoId;
    }
}
