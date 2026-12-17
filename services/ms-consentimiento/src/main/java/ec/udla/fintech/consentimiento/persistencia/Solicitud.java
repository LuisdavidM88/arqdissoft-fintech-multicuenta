package ec.udla.fintech.consentimiento.persistencia;

import ec.udla.fintech.consentimiento.dominio.EstadoSolicitud;
import ec.udla.fintech.consentimiento.dominio.TipoSolicitud;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Instant;
import java.util.UUID;

/** Solicitud de eliminación u oposición de un titular. */
@Entity
@Table(name = "solicitud")
public class Solicitud {

    @Id
    private UUID id;

    @Column(name = "titular_id", nullable = false)
    private UUID titularId;

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo", nullable = false, length = 12)
    private TipoSolicitud tipo;

    @Column(name = "motivo", length = 500)
    private String motivo;

    @Enumerated(EnumType.STRING)
    @Column(name = "estado", nullable = false, length = 12)
    private EstadoSolicitud estado;

    @Column(name = "creada_en", nullable = false)
    private Instant creadaEn;

    @Column(name = "atendida_en")
    private Instant atendidaEn;

    @Column(name = "respuesta", length = 500)
    private String respuesta;

    @Column(name = "atendida_por", length = 80)
    private String atendidaPor;

    @Version
    private Long version;

    protected Solicitud() {
    }

    public static Solicitud recibir(UUID titularId, TipoSolicitud tipo, String motivo, Instant ahora) {
        Solicitud s = new Solicitud();
        s.id = UUID.randomUUID();
        s.titularId = titularId;
        s.tipo = tipo;
        s.motivo = motivo;
        s.estado = EstadoSolicitud.RECIBIDA;
        s.creadaEn = ahora;
        return s;
    }

    public void cambiarEstado(EstadoSolicitud nuevo, String respuesta, String actor, Instant ahora) {
        if (!estado.puedePasarA(nuevo)) {
            throw new IllegalStateException("No se puede pasar de " + estado + " a " + nuevo);
        }
        this.estado = nuevo;
        this.respuesta = respuesta;
        this.atendidaPor = actor;
        if (nuevo.esFinal()) {
            this.atendidaEn = ahora;
        }
    }

    public UUID getId() {
        return id;
    }

    public UUID getTitularId() {
        return titularId;
    }

    public TipoSolicitud getTipo() {
        return tipo;
    }

    public String getMotivo() {
        return motivo;
    }

    public EstadoSolicitud getEstado() {
        return estado;
    }

    public Instant getCreadaEn() {
        return creadaEn;
    }

    public Instant getAtendidaEn() {
        return atendidaEn;
    }

    public String getRespuesta() {
        return respuesta;
    }
}
