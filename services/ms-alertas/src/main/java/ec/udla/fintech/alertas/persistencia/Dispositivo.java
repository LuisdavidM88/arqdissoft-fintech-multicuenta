package ec.udla.fintech.alertas.persistencia;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import org.springframework.data.domain.Persistable;

import java.time.Instant;
import java.util.UUID;

/** Dispositivo móvil del usuario y su token de notificaciones push (Expo). */
@Entity
@Table(name = "dispositivo")
public class Dispositivo implements Persistable<UUID> {

    @Id
    private UUID id;

    @Column(name = "titular_id", nullable = false)
    private UUID titularId;

    @Column(name = "plataforma", nullable = false, length = 10)
    private String plataforma;

    @Column(name = "token_push", nullable = false, length = 200)
    private String tokenPush;

    @Column(name = "registrado_en", nullable = false)
    private Instant registradoEn;

    @Transient
    private boolean nuevo = true;

    protected Dispositivo() {
    }

    public static Dispositivo registrar(UUID titularId, String plataforma, String tokenPush, Instant ahora) {
        Dispositivo d = new Dispositivo();
        d.id = UUID.randomUUID();
        d.titularId = titularId;
        d.plataforma = plataforma;
        d.tokenPush = tokenPush;
        d.registradoEn = ahora;
        return d;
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

    public String getPlataforma() {
        return plataforma;
    }

    public String getTokenPush() {
        return tokenPush;
    }

    public Instant getRegistradoEn() {
        return registradoEn;
    }
}
