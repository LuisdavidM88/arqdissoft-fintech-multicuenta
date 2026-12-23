package ec.udla.fintech.cuentas.aplicacion;

import ec.udla.fintech.cuentas.cache.CacheSaldos;
import ec.udla.fintech.cuentas.cache.SaldoEnCache;
import ec.udla.fintech.cuentas.dominio.Dinero;
import ec.udla.fintech.cuentas.dominio.IntegracionBancariaException;
import ec.udla.fintech.cuentas.dominio.SaldoBancario;
import ec.udla.fintech.cuentas.integracion.SelectorAdaptadorBanco;
import ec.udla.fintech.cuentas.persistencia.CuentaVinculada;
import ec.udla.fintech.cuentas.persistencia.CuentaVinculadaRepositorio;
import ec.udla.fintech.cuentas.seguridad.GestorClavesNoDisponibleException;
import ec.udla.fintech.cuentas.seguridad.ProtectorNumeroCuenta;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;

/**
 * Consulta el saldo de una cuenta con tres niveles:
 * <ol>
 *   <li>Redis, si el saldo tiene menos de 5 minutos (Cache-Aside): no se llama al banco.</li>
 *   <li>El banco, a través de su adaptador protegido por el Circuit Breaker.</li>
 *   <li>Respaldo: si el banco no responde, su circuito está abierto o Vault no está disponible, el último saldo guardado en
 *       PostgreSQL, marcado como CACHE y no reciente.</li>
 * </ol>
 * Antes de todo se revisa que el consentimiento con alcance SALDOS siga vigente.
 * La llamada al banco se hace fuera de cualquier transacción para no retener conexiones a la base.
 */
@Service
public class ServicioSaldos {

    private static final Logger LOG = LoggerFactory.getLogger(ServicioSaldos.class);

    private final SelectorAdaptadorBanco selector;
    private final ProtectorNumeroCuenta protector;
    private final CacheSaldos cache;
    private final CuentaVinculadaRepositorio cuentas;
    private final ControlConsentimientos consentimientos;
    private final Clock reloj;

    public ServicioSaldos(SelectorAdaptadorBanco selector, ProtectorNumeroCuenta protector, CacheSaldos cache,
                          CuentaVinculadaRepositorio cuentas, ControlConsentimientos consentimientos, Clock reloj) {
        this.selector = selector;
        this.protector = protector;
        this.cache = cache;
        this.cuentas = cuentas;
        this.consentimientos = consentimientos;
        this.reloj = reloj;
    }

    public SaldoConsultado consultar(CuentaVinculada cuenta) {
        if (!consentimientos.permiteSaldos(cuenta.getTitularId(), cuenta.getBancoId())) {
            // El consentimiento venció y aún no llega su evento: no se consulta el banco ni se usa la caché
            Dinero ultimo = cuenta.ultimoSaldo();
            if (ultimo == null) {
                throw new SinConsentimientoException(cuenta.getBancoId());
            }
            return new SaldoConsultado(ultimo, FuenteSaldo.CACHE, false, cuenta.getSaldoObtenidoEn(), "SIN_CONSENTIMIENTO");
        }
        Optional<SaldoEnCache> enCache = cache.leer(cuenta.getId());
        if (enCache.isPresent()) {
            return new SaldoConsultado(enCache.get().saldo(), FuenteSaldo.BANCO, true, enCache.get().obtenidoEn(), "REDIS");
        }
        try {
            SaldoBancario saldo = selector.para(cuenta.getBancoId())
                    .consultarSaldo(protector.descifrar(cuenta.getNumeroCifrado()));
            Instant ahora = reloj.instant();
            cache.guardar(cuenta.getId(), saldo.disponible(), ahora);
            cuentas.actualizarSaldo(cuenta.getId(), saldo.disponible().monto(), saldo.disponible().moneda(), ahora);
            return new SaldoConsultado(saldo.disponible(), FuenteSaldo.BANCO, true, ahora, "BANCO");
        } catch (IntegracionBancariaException | GestorClavesNoDisponibleException e) {
            Dinero ultimo = cuenta.ultimoSaldo();
            if (ultimo == null) {
                throw e;
            }
            LOG.warn("Saldo de la cuenta {} servido desde el respaldo: {}", cuenta.getId(), e.getMessage());
            return new SaldoConsultado(ultimo, FuenteSaldo.CACHE, false, cuenta.getSaldoObtenidoEn(), "RESPALDO");
        }
    }
}
