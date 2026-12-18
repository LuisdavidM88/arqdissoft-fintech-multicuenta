package ec.udla.fintech.alertas.persistencia;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ReglaRepositorio extends JpaRepository<Regla, UUID> {

    List<Regla> findByTitularIdOrderByCreadaEn(UUID titularId);

    List<Regla> findByTitularIdAndActivaTrueOrderByCreadaEn(UUID titularId);

    Optional<Regla> findByIdAndTitularId(UUID id, UUID titularId);
}
