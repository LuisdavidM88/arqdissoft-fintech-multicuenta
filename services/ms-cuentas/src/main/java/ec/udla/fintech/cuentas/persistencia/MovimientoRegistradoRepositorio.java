package ec.udla.fintech.cuentas.persistencia;

import ec.udla.fintech.cuentas.dominio.BancoId;
import ec.udla.fintech.cuentas.dominio.TipoMovimiento;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public interface MovimientoRegistradoRepositorio extends JpaRepository<MovimientoRegistrado, UUID> {

    Page<MovimientoRegistrado> findByCuentaIdOrderByFechaDesc(UUID cuentaId, Pageable pagina);

    long countByCuentaId(UUID cuentaId);

    /** Devuelve cuáles de los identificadores recibidos ya están guardados (para no duplicar movimientos). */
    @Query("select m.idExterno from MovimientoRegistrado m where m.cuentaId = :cuentaId and m.idExterno in :ids")
    Set<String> buscarIdsExistentes(@Param("cuentaId") UUID cuentaId, @Param("ids") Collection<String> ids);

    @Query("select sum(m.monto) from MovimientoRegistrado m "
            + "where m.cuentaId = :cuentaId and m.tipo = :tipo and m.fecha >= :desde")
    BigDecimal sumarPorTipoDesde(@Param("cuentaId") UUID cuentaId, @Param("tipo") TipoMovimiento tipo,
                                 @Param("desde") Instant desde);

    /** Total gastado desde una fecha; base del promedio que usa la detección de movimientos inusuales. */
    default BigDecimal totalDebitosDesde(UUID cuentaId, Instant desde) {
        BigDecimal total = sumarPorTipoDesde(cuentaId, TipoMovimiento.DEBITO, desde);
        return total == null ? BigDecimal.ZERO : total;
    }

    List<MovimientoRegistrado> findByCuentaIdAndTipoAndFechaBetween(UUID cuentaId, TipoMovimiento tipo,
                                                                    Instant desde, Instant hasta);

    /** Movimientos de varias cuentas con filtros; las fechas usan [desde, hasta). */
    @Query(value = "select m from MovimientoRegistrado m where m.cuentaId in :cuentas "
            + "and m.fecha >= :desde and m.fecha < :hasta and m.bancoId in :bancos and m.tipo in :tipos "
            + "order by m.fecha desc",
            countQuery = "select count(m) from MovimientoRegistrado m where m.cuentaId in :cuentas "
                    + "and m.fecha >= :desde and m.fecha < :hasta and m.bancoId in :bancos and m.tipo in :tipos")
    Page<MovimientoRegistrado> buscar(@Param("cuentas") Collection<UUID> cuentas, @Param("desde") Instant desde,
                                      @Param("hasta") Instant hasta, @Param("bancos") Collection<BancoId> bancos,
                                      @Param("tipos") Collection<TipoMovimiento> tipos, Pageable pagina);

    @Modifying
    @Query("delete from MovimientoRegistrado m where m.cuentaId = :cuentaId")
    int eliminarDeCuenta(@Param("cuentaId") UUID cuentaId);
}
