package ec.udla.fintech.consentimiento.persistencia;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface RegistroAuditoriaRepositorio extends JpaRepository<RegistroAuditoria, UUID> {

    /** Registros del titular en [desde, hasta), del más reciente al más antiguo. */
    Page<RegistroAuditoria> findByTitularIdAndFechaGreaterThanEqualAndFechaLessThanOrderByFechaDesc(
            UUID titularId, Instant desde, Instant hasta, Pageable pagina);

    List<RegistroAuditoria> findByTitularIdOrderByFechaAsc(UUID titularId);
}
