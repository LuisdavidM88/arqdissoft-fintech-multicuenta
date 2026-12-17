package ec.udla.fintech.cuentas.persistencia;

import ec.udla.fintech.cuentas.dominio.TipoMovimiento;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collection;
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
}
