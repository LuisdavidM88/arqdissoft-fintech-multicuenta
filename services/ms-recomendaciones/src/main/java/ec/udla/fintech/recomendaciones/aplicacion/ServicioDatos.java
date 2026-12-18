package ec.udla.fintech.recomendaciones.aplicacion;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import ec.udla.fintech.recomendaciones.RecomendacionesAplicacion;
import ec.udla.fintech.recomendaciones.dominio.Clasificacion;
import ec.udla.fintech.recomendaciones.dominio.Clasificador;
import ec.udla.fintech.recomendaciones.eventos.EventoConsentimiento;
import ec.udla.fintech.recomendaciones.eventos.EventoMovimientoNuevo;
import ec.udla.fintech.recomendaciones.persistencia.ConsentimientoLocalRepositorio;
import ec.udla.fintech.recomendaciones.persistencia.MovimientoRepositorio;
import ec.udla.fintech.recomendaciones.persistencia.RecalculoPendienteRepositorio;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Aplica los eventos que llegan por RabbitMQ. Ninguno recalcula en el momento: marcan al titular como pendiente y
 * el recálculo programado lo procesa una sola vez por lote. Todo es idempotente y tolera eventos fuera de orden.
 */
@Service
public class ServicioDatos {

    private static final Logger LOG = LoggerFactory.getLogger(ServicioDatos.class);

    private final MovimientoRepositorio movimientos;
    private final ConsentimientoLocalRepositorio consentimientos;
    private final RecalculoPendienteRepositorio pendientes;
    private final Clock reloj;

    public ServicioDatos(MovimientoRepositorio movimientos, ConsentimientoLocalRepositorio consentimientos,
                         RecalculoPendienteRepositorio pendientes, Clock reloj) {
        this.movimientos = movimientos;
        this.consentimientos = consentimientos;
        this.pendientes = pendientes;
        this.reloj = reloj;
    }

    /**
     * Guarda el movimiento con su categoría. Si el titular ya retiró el permiso para ese banco, el movimiento se
     * descarta (llegó después de la revocación). Si todavía no se conoce ningún consentimiento, se guarda: el evento
     * del consentimiento puede llegar después, y la retención borra lo que nunca se autorice.
     */
    @Transactional
    public boolean registrarMovimiento(EventoMovimientoNuevo evento) {
        Instant ahora = reloj.instant();
        if (consentimientos.soloTerminados(evento.titularId(), evento.bancoId(), hoy())) {
            LOG.info("Movimiento {} descartado: el titular retiró el permiso para recomendar con el {}",
                    evento.movimientoId(), evento.bancoId());
            return false;
        }
        Clasificacion clase = Clasificador.clasificar(evento.tipo(), evento.comercio(), evento.descripcion());
        boolean nuevo = movimientos.insertar(evento.movimientoId(), evento.idEvento(), evento.titularId(),
                evento.bancoId(), evento.fecha(), evento.tipo(), evento.monto().abs(), evento.moneda(),
                evento.comercio(), clase.categoria(), clase.servicio(), ahora);
        if (nuevo) {
            pendientes.marcar(evento.titularId(), ahora);
        }
        return nuevo;
    }

    /** Solo interesan los consentimientos para RECOMENDAR_AHORRO; los demás se ignoran (minimización). */
    @Transactional
    public void registrarConsentimiento(EventoConsentimiento evento) {
        if (!EventoConsentimiento.FINALIDAD.equals(evento.finalidad())) {
            return;
        }
        Instant ahora = reloj.instant();
        String alcance = String.join(",", evento.alcance().stream().sorted().toList());
        var estadoActual = consentimientos.estado(evento.consentimientoId());
        if (evento.esOtorgado()) {
            // Un "otorgado" duplicado, o que llega después de su revocación, no cambia nada
            if (estadoActual.isEmpty()) {
                consentimientos.insertar(evento.consentimientoId(), evento.titularId(), evento.bancoId(), alcance,
                        ConsentimientoLocalRepositorio.VIGENTE, evento.vigenteHasta(), ahora);
                pendientes.marcar(evento.titularId(), ahora);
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
        if (!consentimientos.autorizaMovimientos(evento.titularId(), evento.bancoId(), hoy())) {
            int borrados = movimientos.eliminarDeBanco(evento.titularId(), evento.bancoId());
            LOG.info("Consentimiento {} {}: {} movimientos del {} eliminados", evento.consentimientoId(),
                    evento.estadoFinal(), borrados, evento.bancoId());
        }
        pendientes.marcar(evento.titularId(), ahora);
    }

    /** El servicio de cuentas borró los datos de un banco: aquí se borra la copia y se recalcula. */
    @Transactional
    public int eliminarDatosDeBanco(UUID titularId, String bancoId) {
        int borrados = movimientos.eliminarDeBanco(titularId, bancoId);
        pendientes.marcar(titularId, reloj.instant());
        return borrados;
    }

    private LocalDate hoy() {
        return LocalDate.now(reloj.withZone(RecomendacionesAplicacion.ZONA));
    }
}
