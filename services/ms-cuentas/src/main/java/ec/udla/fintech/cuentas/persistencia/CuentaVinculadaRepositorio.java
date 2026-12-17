package ec.udla.fintech.cuentas.persistencia;

import ec.udla.fintech.cuentas.dominio.BancoId;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface CuentaVinculadaRepositorio extends JpaRepository<CuentaVinculada, UUID> {

    List<CuentaVinculada> findByTitularIdAndEstadoOrderByVinculadaEnAsc(UUID titularId, EstadoCuenta estado);

    boolean existsByTitularIdAndBancoIdAndNumeroHuellaAndEstado(UUID titularId, BancoId bancoId, String numeroHuella,
                                                               EstadoCuenta estado);
}
