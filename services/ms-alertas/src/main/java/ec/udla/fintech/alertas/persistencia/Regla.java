package ec.udla.fintech.alertas.persistencia;

import ec.udla.fintech.alertas.dominio.Canales;
import ec.udla.fintech.alertas.dominio.TipoRegla;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalTime;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

/** Regla de alerta que configura el usuario. */
@Entity
@Table(name = "regla")
public class Regla {

    @Id
    private UUID id;

    @Column(name = "titular_id", nullable = false)
    private UUID titularId;

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo", nullable = false, length = 16)
    private TipoRegla tipo;

    @Column(name = "monto_maximo", precision = 14, scale = 2)
    private BigDecimal montoMaximo;

    @Column(name = "hora_desde")
    private LocalTime horaDesde;

    @Column(name = "hora_hasta")
    private LocalTime horaHasta;

    @Column(name = "canales", nullable = false, length = 20)
    private String canales;

    @Column(name = "activa", nullable = false)
    private boolean activa;

    @Column(name = "creada_en", nullable = false)
    private Instant creadaEn;

    @Version
    private Long version;

    protected Regla() {
    }

    public static Regla nueva(UUID titularId, Instant ahora) {
        Regla r = new Regla();
        r.id = UUID.randomUUID();
        r.titularId = titularId;
        r.creadaEn = ahora;
        return r;
    }

    /** Reemplaza la configuración; los parámetros que no corresponden al tipo quedan vacíos. */
    public void configurar(TipoRegla tipo, BigDecimal montoMaximo, LocalTime horaDesde, LocalTime horaHasta,
                           Collection<String> canales, boolean activa) {
        this.tipo = tipo;
        this.montoMaximo = tipo == TipoRegla.MONTO_MAXIMO ? montoMaximo : null;
        this.horaDesde = tipo == TipoRegla.HORARIO ? horaDesde : null;
        this.horaHasta = tipo == TipoRegla.HORARIO ? horaHasta : null;
        this.canales = Canales.aTexto(canales);
        this.activa = activa;
    }

    public UUID getId() {
        return id;
    }

    public UUID getTitularId() {
        return titularId;
    }

    public TipoRegla getTipo() {
        return tipo;
    }

    public BigDecimal getMontoMaximo() {
        return montoMaximo;
    }

    public LocalTime getHoraDesde() {
        return horaDesde;
    }

    public LocalTime getHoraHasta() {
        return horaHasta;
    }

    public List<String> getCanales() {
        return Canales.desdeTexto(canales);
    }

    public boolean isActiva() {
        return activa;
    }
}
