package ec.udla.fintech.cuentas.persistencia;

import ec.udla.fintech.cuentas.dominio.BancoId;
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

import java.time.Instant;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Copia local de un consentimiento. Los estados REVOCADO y VENCIDO son finales: un evento "otorgado" que llega
 * tarde nunca reabre una autorización terminada.
 */
@Entity
@Table(name = "autorizacion_banco")
public class AutorizacionBanco implements Persistable<UUID> {

    public static final String VIGENTE = "VIGENTE";

    @Id
    @Column(name = "consentimiento_id")
    private UUID consentimientoId;

    @Column(name = "titular_id", nullable = false)
    private UUID titularId;

    @Enumerated(EnumType.STRING)
    @Column(name = "banco_id", nullable = false, length = 10)
    private BancoId bancoId;

    @Column(name = "finalidad", nullable = false, length = 40)
    private String finalidad;

    @Column(name = "alcance", nullable = false, length = 40)
    private String alcance;

    @Column(name = "estado", nullable = false, length = 10)
    private String estado;

    @Column(name = "vigente_hasta", nullable = false)
    private LocalDate vigenteHasta;

    @Column(name = "actualizado_en", nullable = false)
    private Instant actualizadoEn;

    @Transient
    private boolean nueva = true;

    protected AutorizacionBanco() {
    }

    public static AutorizacionBanco de(UUID consentimientoId, UUID titularId, BancoId banco, String finalidad,
                                       Set<String> alcance, String estado, LocalDate vigenteHasta, Instant ahora) {
        AutorizacionBanco a = new AutorizacionBanco();
        a.consentimientoId = consentimientoId;
        a.titularId = titularId;
        a.bancoId = banco;
        a.finalidad = finalidad;
        a.alcance = String.join(",", new TreeSet<>(alcance));
        a.estado = estado;
        a.vigenteHasta = vigenteHasta;
        a.actualizadoEn = ahora;
        return a;
    }

    public boolean esFinal() {
        return !VIGENTE.equals(estado);
    }

    public void terminar(String estadoFinal, Instant ahora) {
        this.estado = estadoFinal;
        this.actualizadoEn = ahora;
    }

    public Set<String> getAlcance() {
        return Arrays.stream(alcance.split(",")).filter(s -> !s.isBlank()).collect(Collectors.toSet());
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
        return consentimientoId;
    }

    public UUID getTitularId() {
        return titularId;
    }

    public BancoId getBancoId() {
        return bancoId;
    }

    public String getEstado() {
        return estado;
    }

    public LocalDate getVigenteHasta() {
        return vigenteHasta;
    }
}
