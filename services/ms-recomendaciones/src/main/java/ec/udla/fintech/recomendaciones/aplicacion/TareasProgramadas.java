package ec.udla.fintech.recomendaciones.aplicacion;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.util.UUID;

import ec.udla.fintech.recomendaciones.RecomendacionesAplicacion;
import ec.udla.fintech.recomendaciones.persistencia.MovimientoRepositorio;
import ec.udla.fintech.recomendaciones.persistencia.RecalculoPendienteRepositorio;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Recálculo por lotes (cada 2 s) y retención diaria de los movimientos.
 * Cada titular se recalcula en su propia transacción: si falla uno, su marca vuelve a la tabla y los demás siguen.
 */
@Component
public class TareasProgramadas {

    private static final Logger LOG = LoggerFactory.getLogger(TareasProgramadas.class);

    private final RecalculoPendienteRepositorio pendientes;
    private final MovimientoRepositorio movimientos;
    private final ServicioRecomendaciones recomendaciones;
    private final TransactionTemplate transaccion;
    private final PropiedadesRecomendaciones propiedades;
    private final Clock reloj;

    public TareasProgramadas(RecalculoPendienteRepositorio pendientes, MovimientoRepositorio movimientos,
                             ServicioRecomendaciones recomendaciones, TransactionTemplate transaccion,
                             PropiedadesRecomendaciones propiedades, Clock reloj) {
        this.pendientes = pendientes;
        this.movimientos = movimientos;
        this.recomendaciones = recomendaciones;
        this.transaccion = transaccion;
        this.propiedades = propiedades;
        this.reloj = reloj;
    }

    @Scheduled(fixedDelayString = "${recomendaciones.recalculo.intervalo-ms:2000}")
    public void recalcularPendientes() {
        for (int i = 0; i < propiedades.recalculo().lote(); i++) {
            try {
                Boolean hubo = transaccion.execute(estado -> {
                    var titular = pendientes.tomarSiguiente();
                    titular.ifPresent(recomendaciones::recalcular);
                    return titular.isPresent();
                });
                if (!Boolean.TRUE.equals(hubo)) {
                    return;
                }
            } catch (RuntimeException e) {
                LOG.warn("Falló un recálculo; se reintenta en la próxima pasada: {}", e.getMessage());
                return;
            }
        }
    }

    @Scheduled(cron = "${recomendaciones.retencion.cron:0 30 3 * * *}", zone = "America/Guayaquil")
    public void aplicarRetencion() {
        var ahora = reloj.instant();
        var afectados = transaccion.execute(estado -> {
            var titulares = movimientos.eliminarAnterioresA(ahora.minus(Duration.ofDays(propiedades.retencion().dias())));
            int sinPermiso = movimientos.eliminarSinConsentimiento(
                    ahora.minus(Duration.ofHours(propiedades.retencion().horasSinConsentimiento())),
                    LocalDate.now(reloj.withZone(RecomendacionesAplicacion.ZONA)));
            titulares.forEach((UUID t) -> pendientes.marcar(t, ahora));
            LOG.info("Retención: movimientos antiguos de {} titulares y {} sin consentimiento eliminados",
                    titulares.size(), sinPermiso);
            return titulares.size();
        });
        LOG.debug("Retención aplicada a {} titulares", afectados);
    }
}
