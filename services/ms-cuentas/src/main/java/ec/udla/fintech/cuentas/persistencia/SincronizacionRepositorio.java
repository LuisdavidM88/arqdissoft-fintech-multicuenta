package ec.udla.fintech.cuentas.persistencia;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface SincronizacionRepositorio extends JpaRepository<Sincronizacion, UUID> {

    Optional<Sincronizacion> findByIdAndTitularId(UUID id, UUID titularId);
}
