package ec.udla.fintech.cuentas.persistencia;

import ec.udla.fintech.cuentas.dominio.BancoId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public interface AutorizacionBancoRepositorio extends JpaRepository<AutorizacionBanco, UUID> {

    /** Autorizaciones vigentes del titular para el banco; la fecha se revisa aunque aún no llegue el evento de vencimiento. */
    @Query("select a from AutorizacionBanco a where a.titularId = :titular and a.bancoId = :banco "
            + "and a.estado = 'VIGENTE' and a.vigenteHasta >= :hoy")
    List<AutorizacionBanco> vigentes(@Param("titular") UUID titularId, @Param("banco") BancoId banco,
                                     @Param("hoy") LocalDate hoy);
}
