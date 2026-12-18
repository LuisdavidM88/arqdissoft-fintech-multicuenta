package ec.udla.fintech.alertas.aplicacion;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

import ec.udla.fintech.alertas.eventos.EventoConsentimiento;
import ec.udla.fintech.alertas.persistencia.AlertaRepositorio;
import ec.udla.fintech.alertas.persistencia.ConsentimientoLocalRepositorio;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Mantiene la copia local de los consentimientos para DETECTAR_MOVIMIENTOS_INUSUALES. Si el titular retira ese permiso
 * para un banco (y ningún otro lo cubre), se borran las alertas de ese banco. Es idempotente y tolera eventos fuera
 * de orden: un "otorgado" que llega después de su revocación no lo reabre.
 */
@Service
public class ServicioConsentimientos {

    private static final Logger LOG = LoggerFactory.getLogger(ServicioConsentimientos.class);
    private static final ZoneId ZONA = ZoneId.of("America/Guayaquil");

    private final ConsentimientoLocalRepositorio consentimientos;
    private final AlertaRepositorio alertas;
    private final Clock reloj;

    public ServicioConsentimientos(ConsentimientoLocalRepositorio consentimientos, AlertaRepositorio alertas,
                                   Clock reloj) {
        this.consentimientos = consentimientos;
        this.alertas = alertas;
        this.reloj = reloj;
    }

    /** Los consentimientos de otras finalidades no le conciernen a este servicio y se ignoran (minimización). */
    @Transactional
    public void registrar(EventoConsentimiento evento) {
        if (!EventoConsentimiento.FINALIDAD.equals(evento.finalidad())) {
            return;
        }
        Instant ahora = reloj.instant();
        String alcance = String.join(",", evento.alcance().stream().sorted().toList());
        var estadoActual = consentimientos.estado(evento.consentimientoId());
        if (evento.esOtorgado()) {
            if (estadoActual.isEmpty()) {
                consentimientos.insertar(evento.consentimientoId(), evento.titularId(), evento.bancoId(), alcance,
                        ConsentimientoLocalRepositorio.VIGENTE, evento.vigenteHasta(), ahora);
            }
            return;
        }
        if (estadoActual.isPresent() && !ConsentimientoLocalRepositorio.VIGENTE.equals(estadoActual.get())) {
            return;   // ya estaba terminado: duplicado
        }
        if (estadoActual.isEmpty()) {
            consentimientos.insertar(evento.consentimientoId(), evento.titularId(), evento.bancoId(), alcance,
                    evento.estadoFinal(), evento.vigenteHasta(), ahora);
        } else {
            consentimientos.terminar(evento.consentimientoId(), evento.estadoFinal(), ahora);
        }
        if (!consentimientos.autorizaMovimientos(evento.titularId(), evento.bancoId(), LocalDate.now(reloj.withZone(ZONA)))) {
            int borradas = alertas.eliminarDeBanco(evento.titularId(), evento.bancoId());
            LOG.info("Consentimiento {} {}: {} alertas del {} eliminadas", evento.consentimientoId(),
                    evento.estadoFinal(), borradas, evento.bancoId());
        }
    }
}
