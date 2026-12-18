package ec.udla.fintech.recomendaciones.aplicacion;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import ec.udla.fintech.recomendaciones.RecomendacionesAplicacion;
import ec.udla.fintech.recomendaciones.cache.CacheGastos;
import ec.udla.fintech.recomendaciones.dominio.EstadoRecomendacion;
import ec.udla.fintech.recomendaciones.persistencia.MovimientoRepositorio;
import ec.udla.fintech.recomendaciones.persistencia.Recomendacion;
import ec.udla.fintech.recomendaciones.persistencia.RecomendacionRepositorio;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Service
public class ServicioRecomendaciones {

    private static final Logger LOG = LoggerFactory.getLogger(ServicioRecomendaciones.class);
    private static final EnumSet<EstadoRecomendacion> VIGENTES =
            EnumSet.of(EstadoRecomendacion.NUEVA, EstadoRecomendacion.ACEPTADA);

    private final MovimientoRepositorio movimientos;
    private final RecomendacionRepositorio recomendaciones;
    private final MotorRecomendaciones motor;
    private final CacheGastos cache;
    private final Clock reloj;

    public ServicioRecomendaciones(MovimientoRepositorio movimientos, RecomendacionRepositorio recomendaciones,
                                   MotorRecomendaciones motor, CacheGastos cache, Clock reloj) {
        this.movimientos = movimientos;
        this.recomendaciones = recomendaciones;
        this.motor = motor;
        this.cache = cache;
        this.reloj = reloj;
    }

    /**
     * Vuelve a calcular las recomendaciones del titular solo con los datos autorizados. Las que ya no aplican se
     * borran (por ejemplo, si el titular revocó el consentimiento de un banco); las que siguen conservan su estado.
     * El orden de la lista es de mayor a menor ahorro estimado.
     */
    @Transactional
    public int recalcular(UUID titularId) {
        Instant ahora = reloj.instant();
        List<Propuesta> propuestas = motor.evaluar(movimientos.autorizados(titularId, hoy()));
        Map<String, Recomendacion> existentes = new HashMap<>();
        recomendaciones.findByTitularId(titularId).forEach(r -> existentes.put(r.getClave(), r));
        for (Propuesta propuesta : propuestas) {
            Recomendacion actual = existentes.remove(propuesta.clave());
            if (actual == null) {
                recomendaciones.save(Recomendacion.nueva(titularId, propuesta, ahora));
            } else {
                actual.actualizar(propuesta, ahora);
            }
        }
        recomendaciones.deleteAll(existentes.values());
        invalidarAlConfirmar(titularId);
        LOG.info("Recomendaciones del titular recalculadas: {} vigentes, {} retiradas", propuestas.size(),
                existentes.size());
        return propuestas.size();
    }

    /** La caché se borra después del commit, para que ninguna consulta concurrente guarde datos anteriores. */
    private void invalidarAlConfirmar(UUID titularId) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            cache.invalidar(titularId);
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                cache.invalidar(titularId);
            }
        });
    }

    @Transactional(readOnly = true)
    public List<Recomendacion> vigentes(UUID titularId) {
        return recomendaciones.findByTitularIdAndEstadoInOrderByAhorroMensualDescClaveDesc(titularId, VIGENTES);
    }

    @Transactional
    public Recomendacion cambiarEstado(UUID titularId, UUID recomendacionId, EstadoRecomendacion estado) {
        if (estado == EstadoRecomendacion.NUEVA) {
            throw new IllegalArgumentException("estado: solo se puede aceptar o descartar");
        }
        Recomendacion r = recomendaciones.findByIdAndTitularId(recomendacionId, titularId)
                .orElseThrow(() -> new RecursoNoEncontradoException("La recomendación no existe"));
        r.cambiarEstado(estado, reloj.instant());
        return r;
    }

    /** Resultado de gastosDelMes con la indicación de si salió de la caché. */
    public record ConsultaGastos(GastosMes gastos, boolean desdeCache) {
    }

    @Transactional(readOnly = true)
    public ConsultaGastos gastosDelMes(UUID titularId, YearMonth mes) {
        String clave = mes.toString();
        var enCache = cache.leer(titularId, clave);
        if (enCache.isPresent()) {
            return new ConsultaGastos(enCache.get(), true);
        }
        Instant desde = mes.atDay(1).atStartOfDay(RecomendacionesAplicacion.ZONA).toInstant();
        Instant hasta = mes.plusMonths(1).atDay(1).atStartOfDay(RecomendacionesAplicacion.ZONA).toInstant();
        var porCategoria = movimientos.gastosPorCategoria(titularId, desde, hasta, hoy());
        BigDecimal total = porCategoria.stream().map(MovimientoRepositorio.GastoCategoria::total)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        List<GastosMes.CategoriaGasto> categorias = porCategoria.stream()
                .map(g -> new GastosMes.CategoriaGasto(g.categoria(), g.total(), total.signum() == 0 ? BigDecimal.ZERO
                        : g.total().multiply(BigDecimal.valueOf(100)).divide(total, 1, RoundingMode.HALF_UP)))
                .toList();
        GastosMes gastos = new GastosMes(clave, total, "USD", categorias);
        cache.guardar(titularId, gastos);
        return new ConsultaGastos(gastos, false);
    }

    private LocalDate hoy() {
        return LocalDate.now(reloj.withZone(RecomendacionesAplicacion.ZONA));
    }
}
