package ec.udla.fintech.consentimiento.persistencia;

import ec.udla.fintech.consentimiento.dominio.BancoId;
import ec.udla.fintech.consentimiento.dominio.EstadoConsentimiento;
import ec.udla.fintech.consentimiento.dominio.Finalidad;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ConsentimientoRepositorio extends JpaRepository<Consentimiento, UUID> {

    List<Consentimiento> findByTitularIdOrderByOtorgadoEnDesc(UUID titularId);

    List<Consentimiento> findByTitularIdAndEstadoOrderByOtorgadoEnDesc(UUID titularId, EstadoConsentimiento estado);

    Optional<Consentimiento> findByIdAndTitularId(UUID id, UUID titularId);

    boolean existsByTitularIdAndBancoIdAndFinalidadAndEstado(UUID titularId, BancoId bancoId, Finalidad finalidad,
                                                            EstadoConsentimiento estado);

    /**
     * Consentimientos vigentes cuya fecha ya pasó. Con varias réplicas, cada una toma filas distintas
     * (SKIP LOCKED) y ninguna vence dos veces el mismo consentimiento.
     */
    @Query(value = "select * from consentimiento where estado = 'VIGENTE' and vigente_hasta < :hoy "
            + "order by vigente_hasta limit :limite for update skip locked", nativeQuery = true)
    List<Consentimiento> bloquearVencidos(@Param("hoy") LocalDate hoy, @Param("limite") int limite);
}
