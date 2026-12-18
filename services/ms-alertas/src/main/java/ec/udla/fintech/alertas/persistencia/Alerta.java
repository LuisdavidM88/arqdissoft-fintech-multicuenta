package ec.udla.fintech.alertas.persistencia;

import ec.udla.fintech.alertas.dominio.Canales;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

/** Alerta de un movimiento inusual en la bandeja del usuario. */
@Entity
@Table(name = "alerta")
public class Alerta {

    @Id
    private UUID id;

    @Column(name = "id_evento", nullable = false, unique = true)
    private UUID idEvento;

    @Column(name = "titular_id", nullable = false)
    private UUID titularId;

    @Column(name = "cuenta_id", nullable = false)
    private UUID cuentaId;

    @Column(name = "banco_id", nullable = false, length = 10)
    private String bancoId;

    @Column(name = "movimiento_id", nullable = false)
    private UUID movimientoId;

    @Column(name = "regla_id")
    private UUID reglaId;

    @Column(name = "motivo", nullable = false, length = 400)
    private String motivo;

    @Column(name = "monto", nullable = false, precision = 14, scale = 2)
    private BigDecimal monto;

    @Column(name = "moneda", nullable = false, length = 3)
    private String moneda;

    @Column(name = "comercio", length = 120)
    private String comercio;

    @Column(name = "fecha_movimiento", nullable = false)
    private Instant fechaMovimiento;

    @Column(name = "canales", nullable = false, length = 20)
    private String canales;

    @Column(name = "creada_en", nullable = false)
    private Instant creadaEn;

    @Column(name = "leida", nullable = false)
    private boolean leida;

    @Column(name = "reconocida", nullable = false)
    private boolean reconocida;

    @Version
    private Long version;

    protected Alerta() {
    }

    public static Alerta crear(UUID idEvento, UUID titularId, UUID cuentaId, String bancoId, UUID movimientoId,
                               UUID reglaId, String motivo, BigDecimal monto, String moneda, String comercio,
                               Instant fechaMovimiento, Collection<String> canales, Instant ahora) {
        Alerta a = new Alerta();
        a.id = UUID.randomUUID();
        a.idEvento = idEvento;
        a.titularId = titularId;
        a.cuentaId = cuentaId;
        a.bancoId = bancoId;
        a.movimientoId = movimientoId;
        a.reglaId = reglaId;
        a.motivo = motivo.length() > 400 ? motivo.substring(0, 400) : motivo;
        a.monto = monto;
        a.moneda = moneda;
        a.comercio = comercio;
        a.fechaMovimiento = fechaMovimiento;
        a.canales = Canales.aTexto(canales);
        a.creadaEn = ahora;
        return a;
    }

    public void marcarLeida(boolean leida) {
        this.leida = leida;
    }

    /** El usuario confirma que el movimiento es suyo; también la da por leída. */
    public void reconocer(boolean reconocida) {
        this.reconocida = reconocida;
        if (reconocida) {
            this.leida = true;
        }
    }

    public UUID getId() {
        return id;
    }

    public UUID getIdEvento() {
        return idEvento;
    }

    public UUID getTitularId() {
        return titularId;
    }

    public String getBancoId() {
        return bancoId;
    }

    public UUID getMovimientoId() {
        return movimientoId;
    }

    public UUID getReglaId() {
        return reglaId;
    }

    public String getMotivo() {
        return motivo;
    }

    public BigDecimal getMonto() {
        return monto;
    }

    public String getMoneda() {
        return moneda;
    }

    public String getComercio() {
        return comercio;
    }

    public Instant getFechaMovimiento() {
        return fechaMovimiento;
    }

    public List<String> getCanales() {
        return Canales.desdeTexto(canales);
    }

    public Instant getCreadaEn() {
        return creadaEn;
    }

    public boolean isLeida() {
        return leida;
    }

    public boolean isReconocida() {
        return reconocida;
    }
}
