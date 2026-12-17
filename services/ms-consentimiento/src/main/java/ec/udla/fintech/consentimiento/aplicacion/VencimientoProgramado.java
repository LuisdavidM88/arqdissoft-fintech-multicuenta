package ec.udla.fintech.consentimiento.aplicacion;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;

/** Revisa cada hora los consentimientos cuya vigencia terminó y los marca como vencidos. */
@Component
public class VencimientoProgramado {

    private static final Logger LOG = LoggerFactory.getLogger(VencimientoProgramado.class);

    private final ServicioConsentimientos servicio;
    private final Clock reloj;

    public VencimientoProgramado(ServicioConsentimientos servicio, Clock reloj) {
        this.servicio = servicio;
        this.reloj = reloj;
    }

    @Scheduled(cron = "${consentimiento.vencimiento.cron:0 5 * * * *}", zone = "America/Guayaquil")
    public void vencer() {
        int vencidos = servicio.vencerVigentesAl(Fechas.hoy(reloj));
        if (vencidos > 0) {
            LOG.info("Consentimientos vencidos: {}", vencidos);
        }
    }
}
