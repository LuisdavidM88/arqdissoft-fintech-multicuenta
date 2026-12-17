package ec.udla.fintech.consentimiento.persistencia;

import ec.udla.fintech.consentimiento.dominio.Alcance;
import ec.udla.fintech.consentimiento.dominio.Alcances;
import ec.udla.fintech.consentimiento.dominio.BancoId;
import ec.udla.fintech.consentimiento.dominio.EstadoConsentimiento;
import ec.udla.fintech.consentimiento.dominio.Finalidad;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Set;
import java.util.UUID;

/** Autorización del titular para consultar un banco con una finalidad y un alcance, por tiempo limitado. */
@Entity
@Table(name = "consentimiento")
public class Consentimiento {

    @Id
    private UUID id;

    @Column(name = "titular_id", nullable = false)
    private UUID titularId;

    @Enumerated(EnumType.STRING)
    @Column(name = "banco_id", nullable = false, length = 10)
    private BancoId bancoId;

    @Enumerated(EnumType.STRING)
    @Column(name = "finalidad", nullable = false, length = 40)
    private Finalidad finalidad;

    @Column(name = "alcance", nullable = false, length = 40)
    private String alcance;

    @Enumerated(EnumType.STRING)
    @Column(name = "estado", nullable = false, length = 10)
    private EstadoConsentimiento estado;

    @Column(name = "otorgado_en", nullable = false)
    private Instant otorgadoEn;

    @Column(name = "vigente_hasta", nullable = false)
    private LocalDate vigenteHasta;

    @Column(name = "revocado_en")
    private Instant revocadoEn;

    @Version
    private Long version;

    protected Consentimiento() {
    }

    public static Consentimiento otorgar(UUID titularId, BancoId banco, Finalidad finalidad, Set<Alcance> alcance,
                                         LocalDate vigenteHasta, Instant ahora) {
        Consentimiento c = new Consentimiento();
        c.id = UUID.randomUUID();
        c.titularId = titularId;
        c.bancoId = banco;
        c.finalidad = finalidad;
        c.alcance = Alcances.aTexto(alcance);
        c.estado = EstadoConsentimiento.VIGENTE;
        c.otorgadoEn = ahora;
        c.vigenteHasta = vigenteHasta;
        return c;
    }

    public boolean estaVigente() {
        return estado == EstadoConsentimiento.VIGENTE;
    }

    public void revocar(Instant ahora) {
        exigirVigente();
        this.estado = EstadoConsentimiento.REVOCADO;
        this.revocadoEn = ahora;
    }

    /** Termina el consentimiento porque pasó su fecha de vigencia. */
    public void vencer() {
        exigirVigente();
        this.estado = EstadoConsentimiento.VENCIDO;
    }

    private void exigirVigente() {
        if (!estaVigente()) {
            throw new IllegalStateException("El consentimiento " + id + " ya no está vigente");
        }
    }

    public UUID getId() {
        return id;
    }

    public UUID getTitularId() {
        return titularId;
    }

    public BancoId getBancoId() {
        return bancoId;
    }

    public Finalidad getFinalidad() {
        return finalidad;
    }

    public Set<Alcance> getAlcance() {
        return Alcances.desdeTexto(alcance);
    }

    public EstadoConsentimiento getEstado() {
        return estado;
    }

    public Instant getOtorgadoEn() {
        return otorgadoEn;
    }

    public LocalDate getVigenteHasta() {
        return vigenteHasta;
    }

    public Instant getRevocadoEn() {
        return revocadoEn;
    }
}
