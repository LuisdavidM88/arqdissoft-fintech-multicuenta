package ec.udla.fintech.cuentas.aplicacion;

import ec.udla.fintech.cuentas.dominio.BancoId;
import ec.udla.fintech.cuentas.persistencia.AutorizacionBanco;
import ec.udla.fintech.cuentas.persistencia.AutorizacionBancoRepositorio;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Decide qué datos de un banco se pueden consultar, con la copia local de los consentimientos:
 * SALDOS permite vincular cuentas y consultar saldos; MOVIMIENTOS permite traer movimientos.
 */
@Component
public class ControlConsentimientos {

    public static final String SALDOS = "SALDOS";
    public static final String MOVIMIENTOS = "MOVIMIENTOS";
    private static final ZoneId ZONA = ZoneId.of("America/Guayaquil");

    private final AutorizacionBancoRepositorio autorizaciones;
    private final Clock reloj;

    public ControlConsentimientos(AutorizacionBancoRepositorio autorizaciones, Clock reloj) {
        this.autorizaciones = autorizaciones;
        this.reloj = reloj;
    }

    /** Unión del alcance de todos los consentimientos vigentes del titular para ese banco. */
    @Transactional(readOnly = true)
    public Set<String> alcance(UUID titularId, BancoId banco) {
        Set<String> alcance = new HashSet<>();
        for (AutorizacionBanco a : autorizaciones.vigentes(titularId, banco, LocalDate.now(reloj.withZone(ZONA)))) {
            alcance.addAll(a.getAlcance());
        }
        return alcance;
    }

    public boolean permiteSaldos(UUID titularId, BancoId banco) {
        return alcance(titularId, banco).contains(SALDOS);
    }

    public void exigirSaldos(UUID titularId, BancoId banco) {
        if (!permiteSaldos(titularId, banco)) {
            throw new SinConsentimientoException(banco);
        }
    }
}
