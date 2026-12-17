package ec.udla.fintech.cuentas.persistencia;

import jakarta.persistence.Column;
import jakarta.persistence.Convert;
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
import java.util.List;
import java.util.UUID;

/** Registro de una sincronización pedida por un titular, con el resultado de cada banco. */
@Entity
@Table(name = "sincronizacion")
public class Sincronizacion implements Persistable<UUID> {

    @Id
    private UUID id;

    @Column(name = "titular_id", nullable = false)
    private UUID titularId;

    @Enumerated(EnumType.STRING)
    @Column(name = "estado", nullable = false, length = 12)
    private EstadoSincronizacion estado;

    @Column(name = "iniciada_en", nullable = false)
    private Instant iniciadaEn;

    @Column(name = "terminada_en")
    private Instant terminadaEn;

    @Convert(converter = ConversorResultadosBanco.class)
    @Column(name = "bancos", nullable = false, length = 2000)
    private List<ResultadoBanco> bancos;

    @Transient
    private boolean nueva = true;

    protected Sincronizacion() {
    }

    public static Sincronizacion terminada(UUID titularId, Instant iniciadaEn, Instant terminadaEn,
                                           List<ResultadoBanco> bancos) {
        Sincronizacion s = new Sincronizacion();
        s.id = UUID.randomUUID();
        s.titularId = titularId;
        s.iniciadaEn = iniciadaEn;
        s.terminadaEn = terminadaEn;
        s.bancos = List.copyOf(bancos);
        long correctos = bancos.stream().filter(b -> ResultadoBanco.COMPLETADA.equals(b.estado())).count();
        s.estado = correctos == bancos.size() ? EstadoSincronizacion.COMPLETADA
                : correctos == 0 ? EstadoSincronizacion.FALLIDA : EstadoSincronizacion.PARCIAL;
        return s;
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

    public UUID getTitularId() {
        return titularId;
    }

    public EstadoSincronizacion getEstado() {
        return estado;
    }

    public Instant getIniciadaEn() {
        return iniciadaEn;
    }

    public Instant getTerminadaEn() {
        return terminadaEn;
    }

    public List<ResultadoBanco> getBancos() {
        return bancos;
    }
}
