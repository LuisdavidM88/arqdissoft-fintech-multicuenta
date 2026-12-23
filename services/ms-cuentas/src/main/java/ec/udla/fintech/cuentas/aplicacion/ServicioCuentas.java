package ec.udla.fintech.cuentas.aplicacion;

import ec.udla.fintech.cuentas.cache.CacheSaldos;
import ec.udla.fintech.cuentas.dominio.BancoId;
import ec.udla.fintech.cuentas.dominio.MovimientoBancario;
import ec.udla.fintech.cuentas.dominio.SaldoBancario;
import ec.udla.fintech.cuentas.dominio.TipoMovimiento;
import ec.udla.fintech.cuentas.eventos.EventoMovimientoNuevo;
import ec.udla.fintech.cuentas.eventos.BandejaSalida;
import ec.udla.fintech.cuentas.integracion.AdaptadorBanco;
import ec.udla.fintech.cuentas.integracion.SelectorAdaptadorBanco;
import ec.udla.fintech.cuentas.persistencia.CuentaVinculada;
import ec.udla.fintech.cuentas.persistencia.CuentaVinculadaRepositorio;
import ec.udla.fintech.cuentas.persistencia.EstadoCuenta;
import ec.udla.fintech.cuentas.persistencia.MovimientoRegistrado;
import ec.udla.fintech.cuentas.persistencia.MovimientoRegistradoRepositorio;
import ec.udla.fintech.cuentas.seguridad.ProtectorNumeroCuenta;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

/** Casos de uso del servicio de cuentas: vincular, consultar, desvincular y sincronizar. */
@Service
public class ServicioCuentas {

    private static final Pattern NUMERO_VALIDO = Pattern.compile("^[0-9]{10,20}$");
    private static final Duration VENTANA_PROMEDIO = Duration.ofDays(30);

    private final CuentaVinculadaRepositorio cuentas;
    private final MovimientoRegistradoRepositorio movimientos;
    private final SelectorAdaptadorBanco selector;
    private final ProtectorNumeroCuenta protector;
    private final CacheSaldos cache;
    private final BandejaSalida bandeja;
    private final ControlConsentimientos consentimientos;
    private final Clock reloj;

    public ServicioCuentas(CuentaVinculadaRepositorio cuentas, MovimientoRegistradoRepositorio movimientos,
                           SelectorAdaptadorBanco selector, ProtectorNumeroCuenta protector, CacheSaldos cache,
                           BandejaSalida bandeja, ControlConsentimientos consentimientos, Clock reloj) {
        this.cuentas = cuentas;
        this.movimientos = movimientos;
        this.selector = selector;
        this.protector = protector;
        this.cache = cache;
        this.bandeja = bandeja;
        this.consentimientos = consentimientos;
        this.reloj = reloj;
    }

    /**
     * Vincula una cuenta después de confirmar con el banco que existe. Exige un consentimiento vigente con el
     * alcance SALDOS para ese banco. El número se guarda cifrado.
     */
    @Transactional
    public CuentaVinculada vincular(UUID titularId, BancoId banco, String numeroCuenta, String alias) {
        if (numeroCuenta == null || !NUMERO_VALIDO.matcher(numeroCuenta).matches()) {
            throw new IllegalArgumentException("El número de cuenta debe tener entre 10 y 20 dígitos");
        }
        consentimientos.exigirSaldos(titularId, banco);
        String huella = protector.huella(numeroCuenta);
        if (cuentas.existsByTitularIdAndBancoIdAndNumeroHuellaAndEstado(titularId, banco, huella, EstadoCuenta.ACTIVA)) {
            throw new CuentaYaVinculadaException();
        }
        SaldoBancario saldo = selector.para(banco).consultarSaldo(numeroCuenta);
        Instant ahora = reloj.instant();
        CuentaVinculada cuenta = CuentaVinculada.nueva(titularId, banco, saldo.tipoCuenta(),
                protector.cifrar(numeroCuenta), huella, ProtectorNumeroCuenta.enmascarar(numeroCuenta), alias, ahora);
        cuenta.registrarSaldo(saldo, ahora);
        CuentaVinculada guardada = cuentas.save(cuenta);
        cache.guardar(guardada.getId(), saldo.disponible(), ahora);
        return guardada;
    }

    @Transactional(readOnly = true)
    public List<CuentaVinculada> listar(UUID titularId) {
        return cuentas.findByTitularIdAndEstadoOrderByVinculadaEnAsc(titularId, EstadoCuenta.ACTIVA);
    }

    /** Devuelve la cuenta solo si existe, está activa y pertenece al titular. */
    @Transactional(readOnly = true)
    public CuentaVinculada obtener(UUID titularId, UUID cuentaId) {
        return buscar(titularId, cuentaId).orElseThrow(() -> new CuentaNoVinculadaException(cuentaId));
    }

    public Optional<CuentaVinculada> buscar(UUID titularId, UUID cuentaId) {
        return cuentas.findByIdAndTitularIdAndEstado(cuentaId, titularId, EstadoCuenta.ACTIVA);
    }

    /** Desvincula la cuenta y elimina sus movimientos y su saldo en caché (LOPDP: supresión). */
    @Transactional
    public void desvincular(UUID titularId, UUID cuentaId) {
        CuentaVinculada cuenta = obtener(titularId, cuentaId);
        movimientos.eliminarDeCuenta(cuentaId);
        cuenta.revocar();
        cuentas.save(cuenta);
        cache.borrar(cuentaId);
    }

    /**
     * Trae saldo y movimientos del banco, guarda solo los movimientos que no estaban (idempotente),
     * actualiza el último saldo y deja en la bandeja de salida un evento MovimientoNuevo por cada movimiento
     * nuevo, en la misma transacción; el relevo lo publica en RabbitMQ. Si el banco falla no se guarda ni se publica nada.
     * Respeta el consentimiento: sin SALDOS no se consulta el banco y sin MOVIMIENTOS solo se trae el saldo.
     */
    @Transactional
    public ResultadoSincronizacion sincronizar(UUID cuentaId) {
        CuentaVinculada cuenta = cuentas.findById(cuentaId)
                .filter(CuentaVinculada::estaActiva)
                .orElseThrow(() -> new CuentaNoVinculadaException(cuentaId));
        Set<String> alcance = consentimientos.alcance(cuenta.getTitularId(), cuenta.getBancoId());
        if (!alcance.contains(ControlConsentimientos.SALDOS)) {
            throw new SinConsentimientoException(cuenta.getBancoId());
        }
        String numeroCuenta = protector.descifrar(cuenta.getNumeroCifrado());
        AdaptadorBanco adaptador = selector.para(cuenta.getBancoId());

        SaldoBancario saldo = adaptador.consultarSaldo(numeroCuenta);
        List<MovimientoBancario> recibidos = alcance.contains(ControlConsentimientos.MOVIMIENTOS)
                ? adaptador.consultarMovimientos(numeroCuenta)
                : List.of();

        Map<String, MovimientoBancario> unicos = new LinkedHashMap<>();
        recibidos.forEach(m -> unicos.putIfAbsent(m.idExterno(), m));
        Set<String> yaGuardados = unicos.isEmpty()
                ? Set.of()
                : movimientos.buscarIdsExistentes(cuentaId, unicos.keySet());

        Instant ahora = reloj.instant();
        List<MovimientoRegistrado> nuevos = unicos.values().stream()
                .filter(m -> !yaGuardados.contains(m.idExterno()))
                .map(m -> MovimientoRegistrado.desde(cuentaId, m, ahora))
                .toList();
        movimientos.saveAll(nuevos);
        cuenta.registrarSaldo(saldo, ahora);
        cache.guardar(cuentaId, saldo.disponible(), ahora);

        if (!nuevos.isEmpty()) {
            crearEventos(cuenta, nuevos, ahora).forEach(bandeja::guardar);
        }
        return new ResultadoSincronizacion(cuentaId, cuenta.getBancoId(), saldo.disponible(), recibidos.size(), nuevos);
    }

    /**
     * Borra los datos de un banco cuyo consentimiento terminó. Con soloMovimientos=false además desvincula las
     * cuentas y borra su saldo en caché.
     */
    @Transactional
    public ResultadoEliminacion eliminarDatosDeBanco(UUID titularId, BancoId banco, boolean soloMovimientos) {
        int cuentasEliminadas = 0;
        int movimientosEliminados = 0;
        for (CuentaVinculada cuenta : cuentas.findByTitularIdAndBancoIdAndEstado(titularId, banco, EstadoCuenta.ACTIVA)) {
            movimientosEliminados += movimientos.eliminarDeCuenta(cuenta.getId());
            if (!soloMovimientos) {
                cuenta.revocar();
                cuentas.save(cuenta);
                cache.borrar(cuenta.getId());
                cuentasEliminadas++;
            }
        }
        return new ResultadoEliminacion(cuentasEliminadas, movimientosEliminados);
    }

    /** Arma los eventos con el gasto de la cuenta en los 30 días anteriores a cada movimiento. */
    private List<EventoMovimientoNuevo> crearEventos(CuentaVinculada cuenta, List<MovimientoRegistrado> nuevos,
                                                     Instant ahora) {
        Instant masAntiguo = nuevos.stream().map(MovimientoRegistrado::getFecha).min(Comparator.naturalOrder()).orElseThrow();
        Instant masReciente = nuevos.stream().map(MovimientoRegistrado::getFecha).max(Comparator.naturalOrder()).orElseThrow();
        List<MovimientoRegistrado> debitos = movimientos.findByCuentaIdAndTipoAndFechaBetween(
                cuenta.getId(), TipoMovimiento.DEBITO, masAntiguo.minus(VENTANA_PROMEDIO), masReciente);

        return nuevos.stream().map(m -> {
            Instant inicio = m.getFecha().minus(VENTANA_PROMEDIO);
            List<BigDecimal> previos = debitos.stream()
                    .filter(d -> !d.getId().equals(m.getId()))
                    .filter(d -> !d.getFecha().isBefore(inicio) && d.getFecha().isBefore(m.getFecha()))
                    .map(d -> d.getImporte().monto())
                    .toList();
            BigDecimal promedio = previos.isEmpty() ? null
                    : previos.stream().reduce(BigDecimal.ZERO, BigDecimal::add)
                    .divide(BigDecimal.valueOf(previos.size()), 2, RoundingMode.HALF_UP);
            return new EventoMovimientoNuevo(UUID.randomUUID(), EventoMovimientoNuevo.TIPO, 1, ahora,
                    cuenta.getTitularId(), cuenta.getId(), cuenta.getBancoId(), m.getId(), m.getIdExterno(),
                    m.getFecha(), m.getTipo(), m.getImporte().monto(), m.getImporte().moneda(), m.getDescripcion(),
                    m.getComercio(), new EventoMovimientoNuevo.ContextoGasto(previos.size(), promedio));
        }).toList();
    }
}
