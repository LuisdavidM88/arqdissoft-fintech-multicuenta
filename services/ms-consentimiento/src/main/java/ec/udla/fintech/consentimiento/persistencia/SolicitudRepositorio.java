package ec.udla.fintech.consentimiento.persistencia;

import ec.udla.fintech.consentimiento.dominio.EstadoSolicitud;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface SolicitudRepositorio extends JpaRepository<Solicitud, UUID> {

    Page<Solicitud> findByTitularIdOrderByCreadaEnDesc(UUID titularId, Pageable pagina);

    Page<Solicitud> findByTitularIdAndEstadoOrderByCreadaEnDesc(UUID titularId, EstadoSolicitud estado, Pageable pagina);

    Page<Solicitud> findAllByOrderByCreadaEnDesc(Pageable pagina);

    Page<Solicitud> findByEstadoOrderByCreadaEnDesc(EstadoSolicitud estado, Pageable pagina);
}
