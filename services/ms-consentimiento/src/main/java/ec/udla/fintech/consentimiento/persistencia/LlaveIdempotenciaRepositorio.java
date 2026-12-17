package ec.udla.fintech.consentimiento.persistencia;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface LlaveIdempotenciaRepositorio extends JpaRepository<LlaveIdempotencia, UUID> {
}
