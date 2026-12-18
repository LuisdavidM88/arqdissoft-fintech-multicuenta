package ec.udla.fintech.alertas.aplicacion;

import ec.udla.fintech.alertas.eventos.AlertaCreada;
import ec.udla.fintech.alertas.eventos.BandejaSalida;
import ec.udla.fintech.alertas.eventos.MovimientoInusual;
import ec.udla.fintech.alertas.persistencia.Alerta;
import ec.udla.fintech.alertas.persistencia.AlertaRepositorio;
import ec.udla.fintech.alertas.persistencia.ComerciosReconocidos;
import ec.udla.fintech.alertas.persistencia.ConsentimientoLocalRepositorio;
import ec.udla.fintech.alertas.persistencia.DispositivoRepositorio;
import ec.udla.fintech.alertas.persistencia.ReglaRepositorio;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Bandeja de alertas: crea alertas desde los movimientos inusuales y atiende la API del usuario. */
@Service
public class ServicioAlertas {

    private static final ZoneId ZONA = ZoneId.of("America/Guayaquil");

    private static final Logger LOG = LoggerFactory.getLogger(ServicioAlertas.class);

    private final AlertaRepositorio alertas;
    private final ReglaRepositorio reglas;
    private final DispositivoRepositorio dispositivos;
    private final ComerciosReconocidos comercios;
    private final EvaluadorReglas evaluador;
    private final BandejaSalida bandeja;
    private final ConsentimientoLocalRepositorio consentimientos;
    private final Clock reloj;

    public ServicioAlertas(AlertaRepositorio alertas, ReglaRepositorio reglas, DispositivoRepositorio dispositivos,
                           ComerciosReconocidos comercios, EvaluadorReglas evaluador, BandejaSalida bandeja,
                           ConsentimientoLocalRepositorio consentimientos, Clock reloj) {
        this.alertas = alertas;
        this.reglas = reglas;
        this.dispositivos = dispositivos;
        this.comercios = comercios;
        this.evaluador = evaluador;
        this.bandeja = bandeja;
        this.consentimientos = consentimientos;
        this.reloj = reloj;
    }

    /**
     * Idempotent Consumer: el idEvento es único en la tabla de alertas, así un evento repetido no crea otra alerta.
     * La alerta y su AlertaCreada se guardan en la misma transacción.
     * Limitación de finalidad (LOPDP): solo hay alerta si el titular autorizó DETECTAR_MOVIMIENTOS_INUSUALES con
     * alcance MOVIMIENTOS para ese banco; si no, el movimiento se descarta sin guardar nada.
     */
    @Transactional
    public Optional<Alerta> procesar(MovimientoInusual movimiento) {
        if (alertas.existsByIdEvento(movimiento.idEvento())) {
            LOG.info("MovimientoInusual {} duplicado: ya tiene alerta", movimiento.idEvento());
            return Optional.empty();
        }
        if (!consentimientos.autorizaMovimientos(movimiento.titularId(), movimiento.bancoId(), hoy())) {
            LOG.info("MovimientoInusual {} descartado: el titular no autorizó detectar movimientos inusuales en el {}",
                    movimiento.idEvento(), movimiento.bancoId());
            return Optional.empty();
        }
        Optional<Decision> decision = evaluador.evaluar(movimiento,
                reglas.findByTitularIdAndActivaTrueOrderByCreadaEn(movimiento.titularId()),
                comercios.esReconocido(movimiento.titularId(), movimiento.comercio()));
        if (decision.isEmpty()) {
            LOG.info("MovimientoInusual {} descartado: no cumple ninguna regla del usuario", movimiento.idEvento());
            return Optional.empty();
        }
        Instant ahora = reloj.instant();
        Alerta alerta = alertas.saveAndFlush(Alerta.crear(movimiento.idEvento(), movimiento.titularId(),
                movimiento.cuentaId(), movimiento.bancoId(), movimiento.movimientoId(), decision.get().reglaId(),
                decision.get().motivo(), movimiento.monto(), movimiento.moneda(), movimiento.comercio(),
                movimiento.fecha(), decision.get().canales(), ahora));
        bandeja.guardar(AlertaCreada.de(alerta, dispositivos.findByTitularIdOrderByRegistradoEn(alerta.getTitularId()),
                ahora));
        LOG.info("Alerta {} creada para el movimiento {}: {}", alerta.getId(), movimiento.movimientoId(), alerta.getMotivo());
        return Optional.of(alerta);
    }

    @Transactional(readOnly = true)
    public List<Alerta> listar(UUID titularId, Boolean leida, int pagina, int tamanoPagina) {
        Pageable paginacion = Paginacion.de(pagina, tamanoPagina);
        return (leida == null
                ? alertas.findByTitularIdOrderByCreadaEnDesc(titularId, paginacion)
                : alertas.findByTitularIdAndLeidaOrderByCreadaEnDesc(titularId, leida, paginacion)).getContent();
    }

    /** Marca la alerta como leída o reconocida. Reconocerla aprende el comercio para la regla COMERCIO_NUEVO. */
    @Transactional
    public Alerta cambiar(UUID titularId, UUID alertaId, Boolean leida, Boolean reconocida) {
        if (leida == null && reconocida == null) {
            throw new IllegalArgumentException("Envía leida o reconocida");
        }
        Alerta alerta = alertas.findByIdAndTitularId(alertaId, titularId)
                .orElseThrow(() -> new RecursoNoEncontradoException("No existe la alerta " + alertaId));
        if (leida != null) {
            alerta.marcarLeida(leida);
        }
        if (reconocida != null) {
            alerta.reconocer(reconocida);
            if (reconocida) {
                comercios.reconocer(titularId, alerta.getComercio(), reloj.instant());
            }
        }
        return alerta;
    }

    private LocalDate hoy() {
        return LocalDate.now(reloj.withZone(ZONA));
    }

    /** El consentimiento del banco terminó y sus movimientos se borraron: las alertas derivadas también. */
    @Transactional
    public int eliminarDeBanco(UUID titularId, String bancoId) {
        return alertas.eliminarDeBanco(titularId, bancoId);
    }
}
