package ec.udla.fintech.cuentas.aplicacion;

import ec.udla.fintech.cuentas.dominio.BancoId;
import ec.udla.fintech.cuentas.dominio.MovimientoBancario;
import ec.udla.fintech.cuentas.dominio.SaldoBancario;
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

import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

/** Casos de uso del servicio de cuentas: vincular una cuenta y sincronizar sus movimientos. */
@Service
public class ServicioCuentas {

    private static final Pattern NUMERO_VALIDO = Pattern.compile("^[0-9]{10,20}$");

    private final CuentaVinculadaRepositorio cuentas;
    private final MovimientoRegistradoRepositorio movimientos;
    private final SelectorAdaptadorBanco selector;
    private final ProtectorNumeroCuenta protector;
    private final Clock reloj;

    public ServicioCuentas(CuentaVinculadaRepositorio cuentas, MovimientoRegistradoRepositorio movimientos,
                           SelectorAdaptadorBanco selector, ProtectorNumeroCuenta protector, Clock reloj) {
        this.cuentas = cuentas;
        this.movimientos = movimientos;
        this.selector = selector;
        this.protector = protector;
        this.reloj = reloj;
    }

    /**
     * Vincula una cuenta después de confirmar con el banco que existe. El número se guarda cifrado.
     */
    @Transactional
    public CuentaVinculada vincular(UUID titularId, BancoId banco, String numeroCuenta, String alias) {
        if (numeroCuenta == null || !NUMERO_VALIDO.matcher(numeroCuenta).matches()) {
            throw new IllegalArgumentException("El número de cuenta debe tener entre 10 y 20 dígitos");
        }
        String huella = protector.huella(numeroCuenta);
        if (cuentas.existsByTitularIdAndBancoIdAndNumeroHuellaAndEstado(titularId, banco, huella, EstadoCuenta.ACTIVA)) {
            throw new CuentaYaVinculadaException();
        }
        SaldoBancario saldo = selector.para(banco).consultarSaldo(numeroCuenta);
        Instant ahora = reloj.instant();
        CuentaVinculada cuenta = CuentaVinculada.nueva(titularId, banco, saldo.tipoCuenta(),
                protector.cifrar(numeroCuenta), huella, ProtectorNumeroCuenta.enmascarar(numeroCuenta), alias, ahora);
        cuenta.registrarSaldo(saldo, ahora);
        return cuentas.save(cuenta);
    }

    /**
     * Trae saldo y movimientos del banco, guarda solo los movimientos que no estaban (idempotente) y
     * actualiza el último saldo conocido. Si el banco falla no se guarda nada.
     */
    @Transactional
    public ResultadoSincronizacion sincronizar(UUID cuentaId) {
        CuentaVinculada cuenta = cuentas.findById(cuentaId)
                .filter(CuentaVinculada::estaActiva)
                .orElseThrow(() -> new CuentaNoVinculadaException(cuentaId));
        String numeroCuenta = protector.descifrar(cuenta.getNumeroCifrado());
        AdaptadorBanco adaptador = selector.para(cuenta.getBancoId());

        SaldoBancario saldo = adaptador.consultarSaldo(numeroCuenta);
        List<MovimientoBancario> recibidos = adaptador.consultarMovimientos(numeroCuenta);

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
        return new ResultadoSincronizacion(cuentaId, cuenta.getBancoId(), saldo.disponible(), recibidos.size(), nuevos);
    }
}
