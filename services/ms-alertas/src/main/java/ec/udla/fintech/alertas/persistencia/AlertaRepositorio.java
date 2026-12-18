package ec.udla.fintech.alertas.persistencia;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface AlertaRepositorio extends JpaRepository<Alerta, UUID> {

    boolean existsByIdEvento(UUID idEvento);

    Page<Alerta> findByTitularIdOrderByCreadaEnDesc(UUID titularId, Pageable pagina);

    Page<Alerta> findByTitularIdAndLeidaOrderByCreadaEnDesc(UUID titularId, boolean leida, Pageable pagina);

    Optional<Alerta> findByIdAndTitularId(UUID id, UUID titularId);

    long countByTitularId(UUID titularId);

    /** Borra las alertas que salieron de los movimientos de un banco cuyo consentimiento terminó. */
    @Modifying
    @Query("delete from Alerta a where a.titularId = :titular and a.bancoId = :banco")
    int eliminarDeBanco(@Param("titular") UUID titularId, @Param("banco") String bancoId);
}
