package ec.udla.fintech.recomendaciones.persistencia;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import ec.udla.fintech.recomendaciones.dominio.EstadoRecomendacion;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RecomendacionRepositorio extends JpaRepository<Recomendacion, UUID> {

    List<Recomendacion> findByTitularId(UUID titularId);

    List<Recomendacion> findByTitularIdAndEstadoInOrderByAhorroMensualDescClaveDesc(
            UUID titularId, Collection<EstadoRecomendacion> estados);

    Optional<Recomendacion> findByIdAndTitularId(UUID id, UUID titularId);

    long countByTitularId(UUID titularId);
}
