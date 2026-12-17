package ec.udla.fintech.cuentas.persistencia;

import ec.udla.fintech.cuentas.dominio.BancoId;
import ec.udla.fintech.cuentas.dominio.Dinero;
import ec.udla.fintech.cuentas.dominio.SaldoBancario;
import ec.udla.fintech.cuentas.dominio.TipoCuenta;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Cuenta bancaria que un titular vinculó a la plataforma. El número real solo se guarda cifrado; para
 * buscar duplicados se usa una huella (HMAC) y para mostrarlo, la versión enmascarada.
 */
@Entity
@Table(name = "cuenta_vinculada")
public class CuentaVinculada {

    @Id
    private UUID id;

    @Column(name = "titular_id", nullable = false)
    private UUID titularId;

    @Enumerated(EnumType.STRING)
    @Column(name = "banco_id", nullable = false, length = 10)
    private BancoId bancoId;

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo", length = 20)
    private TipoCuenta tipo;

    @Column(name = "numero_cifrado", nullable = false)
    private String numeroCifrado;

    @Column(name = "numero_huella", nullable = false, length = 64)
    private String numeroHuella;

    @Column(name = "numero_enmascarado", nullable = false, length = 20)
    private String numeroEnmascarado;

    @Column(name = "alias", length = 40)
    private String alias;

    @Enumerated(EnumType.STRING)
    @Column(name = "estado", nullable = false, length = 12)
    private EstadoCuenta estado;

    @Column(name = "saldo_monto", precision = 19, scale = 2)
    private BigDecimal saldoMonto;

    @Column(name = "saldo_moneda", length = 3)
    private String saldoMoneda;

    @Column(name = "saldo_obtenido_en")
    private Instant saldoObtenidoEn;

    @Column(name = "vinculada_en", nullable = false)
    private Instant vinculadaEn;

    @Version
    private Long version;

    protected CuentaVinculada() {
    }

    public static CuentaVinculada nueva(UUID titularId, BancoId banco, TipoCuenta tipo, String numeroCifrado,
                                        String numeroHuella, String numeroEnmascarado, String alias, Instant ahora) {
        CuentaVinculada cuenta = new CuentaVinculada();
        cuenta.id = UUID.randomUUID();
        cuenta.titularId = titularId;
        cuenta.bancoId = banco;
        cuenta.tipo = tipo;
        cuenta.numeroCifrado = numeroCifrado;
        cuenta.numeroHuella = numeroHuella;
        cuenta.numeroEnmascarado = numeroEnmascarado;
        cuenta.alias = alias;
        cuenta.estado = EstadoCuenta.ACTIVA;
        cuenta.vinculadaEn = ahora;
        return cuenta;
    }

    /** Guarda el último saldo conocido; se mostrará cuando el banco no responda. */
    public void registrarSaldo(SaldoBancario saldo, Instant obtenidoEn) {
        this.saldoMonto = saldo.disponible().monto();
        this.saldoMoneda = saldo.disponible().moneda();
        this.saldoObtenidoEn = obtenidoEn;
        if (this.tipo == null) {
            this.tipo = saldo.tipoCuenta();
        }
    }

    public Dinero ultimoSaldo() {
        return saldoMonto == null ? null : new Dinero(saldoMonto, saldoMoneda);
    }

    public void revocar() {
        this.estado = EstadoCuenta.REVOCADA;
    }

    public boolean estaActiva() {
        return estado == EstadoCuenta.ACTIVA;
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

    public TipoCuenta getTipo() {
        return tipo;
    }

    public String getNumeroCifrado() {
        return numeroCifrado;
    }

    public String getNumeroHuella() {
        return numeroHuella;
    }

    public String getNumeroEnmascarado() {
        return numeroEnmascarado;
    }

    public String getAlias() {
        return alias;
    }

    public EstadoCuenta getEstado() {
        return estado;
    }

    public Instant getSaldoObtenidoEn() {
        return saldoObtenidoEn;
    }

    public Instant getVinculadaEn() {
        return vinculadaEn;
    }
}
