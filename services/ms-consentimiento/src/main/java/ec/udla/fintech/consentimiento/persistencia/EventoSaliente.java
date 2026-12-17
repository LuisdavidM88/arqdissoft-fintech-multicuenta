package ec.udla.fintech.consentimiento.persistencia;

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

/** Evento guardado en la bandeja de salida, pendiente de publicarse en RabbitMQ. */
@Entity
@Table(name = "evento_saliente")
public class EventoSaliente implements Persistable<UUID> {

    @Id
    private UUID id;

    @Column(name = "tipo", nullable = false, length = 40)
    private String tipo;

    @Column(name = "clave_enrutamiento", nullable = false, length = 60)
    private String claveEnrutamiento;

    @Column(name = "carga", nullable = false, columnDefinition = "text")
    private String carga;

    @Column(name = "creado_en", nullable = false)
    private Instant creadoEn;

    @Column(name = "publicado_en")
    private Instant publicadoEn;

    @Column(name = "intentos", nullable = false)
    private int intentos;

    @Column(name = "ultimo_error", length = 300)
    private String ultimoError;

    @Transient
    private boolean nuevo = true;

    protected EventoSaliente() {
    }

    public static EventoSaliente pendiente(UUID id, String tipo, String claveEnrutamiento, String carga, Instant creadoEn) {
        EventoSaliente e = new EventoSaliente();
        e.id = id;
        e.tipo = tipo;
        e.claveEnrutamiento = claveEnrutamiento;
        e.carga = carga;
        e.creadoEn = creadoEn;
        return e;
    }

    public void marcarPublicado(Instant ahora) {
        this.intentos++;
        this.publicadoEn = ahora;
        this.ultimoError = null;
    }

    public void registrarFallo(String error) {
        this.intentos++;
        this.ultimoError = error == null ? "desconocido" : error.substring(0, Math.min(error.length(), 300));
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

    public String getTipo() {
        return tipo;
    }

    public String getClaveEnrutamiento() {
        return claveEnrutamiento;
    }

    public String getCarga() {
        return carga;
    }

    public Instant getCreadoEn() {
        return creadoEn;
    }

    public Instant getPublicadoEn() {
        return publicadoEn;
    }

    public int getIntentos() {
        return intentos;
    }

    public String getUltimoError() {
        return ultimoError;
    }
}
