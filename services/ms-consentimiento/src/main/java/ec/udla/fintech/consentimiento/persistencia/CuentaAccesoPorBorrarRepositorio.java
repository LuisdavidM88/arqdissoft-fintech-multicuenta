package ec.udla.fintech.consentimiento.persistencia;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface CuentaAccesoPorBorrarRepositorio extends JpaRepository<CuentaAccesoPorBorrar, UUID> {

    /** SKIP LOCKED: con varias réplicas, cada una toma usuarios distintos. */
    @Query(value = "select * from cuenta_acceso_por_borrar order by pedida_en limit :limite for update skip locked",
            nativeQuery = true)
    List<CuentaAccesoPorBorrar> bloquearPendientes(@Param("limite") int limite);
}
