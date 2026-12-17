package ec.udla.fintech.cuentas.persistencia;

import ec.udla.fintech.cuentas.dominio.BancoId;
import ec.udla.fintech.cuentas.dominio.Dinero;
import ec.udla.fintech.cuentas.dominio.MovimientoBancario;
import ec.udla.fintech.cuentas.dominio.TipoMovimiento;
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

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Movimiento ya traducido al modelo común y guardado. La pareja (cuenta, idExterno) es única. */
@Entity
@Table(name = "movimiento")
public class MovimientoRegistrado implements Persistable<UUID> {

    private static final int LARGO_DESCRIPCION = 200;
    private static final int LARGO_COMERCIO = 80;

    @Id
    private UUID id;

    @Column(name = "cuenta_id", nullable = false)
    private UUID cuentaId;

    @Enumerated(EnumType.STRING)
    @Column(name = "banco_id", nullable = false, length = 10)
    private BancoId bancoId;

    @Column(name = "id_externo", nullable = false, length = 80)
    private String idExterno;

    @Column(name = "fecha", nullable = false)
    private Instant fecha;

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo", nullable = false, length = 7)
    private TipoMovimiento tipo;

    @Column(name = "monto", nullable = false, precision = 19, scale = 2)
    private BigDecimal monto;

    @Column(name = "moneda", nullable = false, length = 3)
    private String moneda;

    @Column(name = "descripcion", length = LARGO_DESCRIPCION)
    private String descripcion;

    @Column(name = "comercio", length = LARGO_COMERCIO)
    private String comercio;

    @Column(name = "registrado_en", nullable = false)
    private Instant registradoEn;

    @Transient
    private boolean nuevo = true;

    protected MovimientoRegistrado() {
    }

    public static MovimientoRegistrado desde(UUID cuentaId, MovimientoBancario movimiento, Instant ahora) {
        MovimientoRegistrado registro = new MovimientoRegistrado();
        registro.id = UUID.randomUUID();
        registro.cuentaId = cuentaId;
        registro.bancoId = movimiento.banco();
        registro.idExterno = movimiento.idExterno();
        registro.fecha = movimiento.fecha();
        registro.tipo = movimiento.tipo();
        registro.monto = movimiento.importe().monto();
        registro.moneda = movimiento.importe().moneda();
        registro.descripcion = recortar(movimiento.descripcion(), LARGO_DESCRIPCION);
        registro.comercio = recortar(movimiento.comercio(), LARGO_COMERCIO);
        registro.registradoEn = ahora;
        return registro;
    }

    private static String recortar(String texto, int largo) {
        return texto == null || texto.length() <= largo ? texto : texto.substring(0, largo);
    }

    @PostLoad
    @PostPersist
    void marcarComoGuardado() {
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

    public UUID getCuentaId() {
        return cuentaId;
    }

    public BancoId getBancoId() {
        return bancoId;
    }

    public String getIdExterno() {
        return idExterno;
    }

    public Instant getFecha() {
        return fecha;
    }

    public TipoMovimiento getTipo() {
        return tipo;
    }

    public Dinero getImporte() {
        return new Dinero(monto, moneda);
    }

    public String getDescripcion() {
        return descripcion;
    }

    public String getComercio() {
        return comercio;
    }

    public Instant getRegistradoEn() {
        return registradoEn;
    }
}
