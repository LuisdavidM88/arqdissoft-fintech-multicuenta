package ec.udla.fintech.consentimiento.persistencia;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface EventoSalienteRepositorio extends JpaRepository<EventoSaliente, UUID> {

    /**
     * Toma en orden los eventos aún no publicados. SKIP LOCKED permite varias réplicas del servicio: cada una
     * publica filas distintas.
     */
    @Query(value = "select * from evento_saliente where publicado_en is null order by creado_en "
            + "limit :limite for update skip locked", nativeQuery = true)
    List<EventoSaliente> bloquearPendientes(@Param("limite") int limite);

    long countByPublicadoEnIsNull();
}
