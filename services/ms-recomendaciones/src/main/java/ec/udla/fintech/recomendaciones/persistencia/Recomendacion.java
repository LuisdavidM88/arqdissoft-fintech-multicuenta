package ec.udla.fintech.recomendaciones.persistencia;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import ec.udla.fintech.recomendaciones.aplicacion.Propuesta;
import ec.udla.fintech.recomendaciones.dominio.EstadoRecomendacion;
import ec.udla.fintech.recomendaciones.dominio.Estrategia;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

@Entity
@Table(name = "recomendacion")
public class Recomendacion {

    @Id
    private UUID id;

    @Column(name = "titular_id", nullable = false)
    private UUID titularId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Estrategia estrategia;

    @Column(nullable = false)
    private String clave;

    @Column(nullable = false)
    private String titulo;

    @Column(nullable = false)
    private String descripcion;

    @Column(name = "ahorro_mensual", nullable = false)
    private BigDecimal ahorroMensual;

    @Column(nullable = false)
    private String moneda;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private EstadoRecomendacion estado;

    @Column(name = "generada_en", nullable = false)
    private Instant generadaEn;

    @Column(name = "actualizada_en", nullable = false)
    private Instant actualizadaEn;

    @Version
    private long version;

    protected Recomendacion() {
    }

    public static Recomendacion nueva(UUID titularId, Propuesta propuesta, Instant ahora) {
        Recomendacion r = new Recomendacion();
        r.id = UUID.randomUUID();
        r.titularId = titularId;
        r.clave = propuesta.clave();
        r.moneda = "USD";
        r.estado = EstadoRecomendacion.NUEVA;
        r.generadaEn = ahora;
        r.actualizar(propuesta, ahora);
        return r;
    }

    /** Un recálculo actualiza el texto y el ahorro, pero respeta lo que el usuario decidió (aceptada o descartada). */
    public void actualizar(Propuesta propuesta, Instant ahora) {
        this.estrategia = propuesta.estrategia();
        this.titulo = propuesta.titulo();
        this.descripcion = propuesta.descripcion();
        this.ahorroMensual = propuesta.ahorroMensual();
        this.actualizadaEn = ahora;
    }

    public void cambiarEstado(EstadoRecomendacion nuevo, Instant ahora) {
        this.estado = nuevo;
        this.actualizadaEn = ahora;
    }

    public UUID getId() {
        return id;
    }

    public UUID getTitularId() {
        return titularId;
    }

    public Estrategia getEstrategia() {
        return estrategia;
    }

    public String getClave() {
        return clave;
    }

    public String getTitulo() {
        return titulo;
    }

    public String getDescripcion() {
        return descripcion;
    }

    public BigDecimal getAhorroMensual() {
        return ahorroMensual;
    }

    public String getMoneda() {
        return moneda;
    }

    public EstadoRecomendacion getEstado() {
        return estado;
    }

    public Instant getGeneradaEn() {
        return generadaEn;
    }
}
