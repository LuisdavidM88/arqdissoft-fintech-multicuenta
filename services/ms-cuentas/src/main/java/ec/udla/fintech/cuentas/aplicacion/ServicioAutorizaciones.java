package ec.udla.fintech.cuentas.aplicacion;

import ec.udla.fintech.cuentas.eventos.EventoConsentimiento;
import ec.udla.fintech.cuentas.eventos.EventoDatosEliminados;
import ec.udla.fintech.cuentas.persistencia.AutorizacionBanco;
import ec.udla.fintech.cuentas.persistencia.AutorizacionBancoRepositorio;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Aplica los eventos del servicio de consentimiento a la copia local. Cuando un consentimiento termina
 * (revocado o vencido) borra lo que ya no está autorizado:
 * <ul>
 *   <li>sin SALDOS vigente para el banco: las cuentas se desvinculan y se borran sus movimientos y su caché;</li>
 *   <li>con SALDOS pero sin MOVIMIENTOS: solo se borran los movimientos.</li>
 * </ul>
 * Es idempotente y tolera eventos fuera de orden.
 */
@Service
public class ServicioAutorizaciones {

    private static final Logger LOG = LoggerFactory.getLogger(ServicioAutorizaciones.class);

    private final AutorizacionBancoRepositorio autorizaciones;
    private final ControlConsentimientos control;
    private final ServicioCuentas servicioCuentas;
    private final ApplicationEventPublisher eventos;
    private final Clock reloj;

    public ServicioAutorizaciones(AutorizacionBancoRepositorio autorizaciones, ControlConsentimientos control,
                                  ServicioCuentas servicioCuentas, ApplicationEventPublisher eventos, Clock reloj) {
        this.autorizaciones = autorizaciones;
        this.control = control;
        this.servicioCuentas = servicioCuentas;
        this.eventos = eventos;
        this.reloj = reloj;
    }

    @Transactional
    public void registrar(EventoConsentimiento evento) {
        Instant ahora = reloj.instant();
        Optional<AutorizacionBanco> actual = autorizaciones.findById(evento.consentimientoId());
        if (evento.esOtorgado()) {
            if (actual.isEmpty()) {
                autorizaciones.save(AutorizacionBanco.de(evento.consentimientoId(), evento.titularId(), evento.bancoId(),
                        evento.finalidad(), evento.alcance(), AutorizacionBanco.VIGENTE, evento.vigenteHasta(), ahora));
            }
            return;   // un duplicado, o un "otorgado" que llega después de su revocación, no cambia nada
        }
        if (actual.isPresent() && actual.get().esFinal()) {
            LOG.info("Evento {} duplicado: el consentimiento {} ya estaba terminado", evento.idEvento(),
                    evento.consentimientoId());
            return;
        }
        String estadoFinal = evento.estadoFinal();
        AutorizacionBanco autorizacion = actual.orElseGet(() -> AutorizacionBanco.de(evento.consentimientoId(),
                evento.titularId(), evento.bancoId(), evento.finalidad(), evento.alcance(), estadoFinal,
                evento.vigenteHasta(), ahora));
        autorizacion.terminar(estadoFinal, ahora);
        autorizaciones.saveAndFlush(autorizacion);

        Set<String> restante = control.alcance(evento.titularId(), evento.bancoId());
        boolean soloMovimientos;
        if (!restante.contains(ControlConsentimientos.SALDOS)) {
            soloMovimientos = false;
        } else if (!restante.contains(ControlConsentimientos.MOVIMIENTOS)) {
            soloMovimientos = true;
        } else {
            LOG.info("Otro consentimiento vigente sigue cubriendo {} del titular; no se borra nada", evento.bancoId());
            return;
        }
        ResultadoEliminacion eliminado = servicioCuentas.eliminarDatosDeBanco(evento.titularId(), evento.bancoId(),
                soloMovimientos);
        LOG.info("Consentimiento {} terminado ({}): {} cuentas y {} movimientos del {} eliminados",
                evento.consentimientoId(), estadoFinal, eliminado.cuentas(), eliminado.movimientos(), evento.bancoId());
        // Identificador derivado del evento recibido: si se reprocesa, el servicio de consentimiento lo descarta
        UUID idEvento = UUID.nameUUIDFromBytes(("datos-eliminados:" + evento.idEvento()).getBytes(StandardCharsets.UTF_8));
        eventos.publishEvent(new EventoDatosEliminados(idEvento, EventoDatosEliminados.TIPO, 1, ahora,
                evento.titularId(), evento.bancoId(), evento.consentimientoId(), eliminado.cuentas(),
                eliminado.movimientos(), soloMovimientos));
    }
}
