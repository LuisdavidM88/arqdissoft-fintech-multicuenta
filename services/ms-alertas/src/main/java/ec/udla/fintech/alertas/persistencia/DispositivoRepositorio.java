package ec.udla.fintech.alertas.persistencia;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface DispositivoRepositorio extends JpaRepository<Dispositivo, UUID> {

    List<Dispositivo> findByTitularIdOrderByRegistradoEn(UUID titularId);

    boolean existsByTitularIdAndTokenPush(UUID titularId, String tokenPush);

    void deleteByTokenPushAndTitularIdNot(String tokenPush, UUID titularId);
}
