package ec.udla.fintech.cuentas.persistencia;

import ec.udla.fintech.cuentas.dominio.BancoId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CuentaVinculadaRepositorio extends JpaRepository<CuentaVinculada, UUID> {

    List<CuentaVinculada> findByTitularIdAndEstadoOrderByVinculadaEnAsc(UUID titularId, EstadoCuenta estado);

    boolean existsByTitularIdAndBancoIdAndNumeroHuellaAndEstado(UUID titularId, BancoId bancoId, String numeroHuella,
                                                               EstadoCuenta estado);

    Optional<CuentaVinculada> findByIdAndTitularIdAndEstado(UUID id, UUID titularId, EstadoCuenta estado);

    List<CuentaVinculada> findByTitularIdAndBancoIdAndEstado(UUID titularId, BancoId bancoId, EstadoCuenta estado);

    /** Actualiza solo el último saldo conocido, sin cargar la entidad ni retener la transacción. */
    @Transactional
    @Modifying
    @Query("update CuentaVinculada c set c.saldoMonto = :monto, c.saldoMoneda = :moneda, c.saldoObtenidoEn = :obtenidoEn "
            + "where c.id = :id")
    int actualizarSaldo(@Param("id") UUID id, @Param("monto") BigDecimal monto, @Param("moneda") String moneda,
                        @Param("obtenidoEn") Instant obtenidoEn);
}
