package ec.udla.fintech.cuentas.aplicacion;

import ec.udla.fintech.cuentas.dominio.BancoId;
import ec.udla.fintech.cuentas.dominio.IntegracionBancariaException;
import ec.udla.fintech.cuentas.persistencia.CuentaVinculada;
import ec.udla.fintech.cuentas.persistencia.ResultadoBanco;
import ec.udla.fintech.cuentas.persistencia.Sincronizacion;
import ec.udla.fintech.cuentas.persistencia.SincronizacionRepositorio;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Sincroniza todas las cuentas activas de un titular. Cada cuenta va en su propia transacción: si un
 * banco está caído (o su circuito abierto) o ya no hay consentimiento para él, los demás bancos igual se
 * sincronizan y el resultado queda PARCIAL.
 */
@Service
public class ServicioSincronizacion {

    private static final Logger LOG = LoggerFactory.getLogger(ServicioSincronizacion.class);

    private final ServicioCuentas servicioCuentas;
    private final SincronizacionRepositorio sincronizaciones;
    private final Clock reloj;

    public ServicioSincronizacion(ServicioCuentas servicioCuentas, SincronizacionRepositorio sincronizaciones, Clock reloj) {
        this.servicioCuentas = servicioCuentas;
        this.sincronizaciones = sincronizaciones;
        this.reloj = reloj;
    }

    /** @param bancos bancos a sincronizar; vacío o null para todos */
    public Sincronizacion sincronizarTitular(UUID titularId, Collection<BancoId> bancos) {
        Instant inicio = reloj.instant();
        Map<BancoId, int[]> nuevosPorBanco = new EnumMap<>(BancoId.class);
        Map<BancoId, String> fallaPorBanco = new EnumMap<>(BancoId.class);
        for (CuentaVinculada cuenta : servicioCuentas.listar(titularId)) {
            BancoId banco = cuenta.getBancoId();
            if (bancos != null && !bancos.isEmpty() && !bancos.contains(banco)) {
                continue;
            }
            nuevosPorBanco.putIfAbsent(banco, new int[1]);
            try {
                nuevosPorBanco.get(banco)[0] += servicioCuentas.sincronizar(cuenta.getId()).cantidadNuevos();
            } catch (SinConsentimientoException e) {
                LOG.info("La cuenta {} no se sincroniza: no hay consentimiento vigente para {}", cuenta.getId(), banco);
                fallaPorBanco.put(banco, ResultadoBanco.SIN_CONSENTIMIENTO);
            } catch (IntegracionBancariaException e) {
                LOG.warn("No se pudo sincronizar la cuenta {} del {}: {}", cuenta.getId(), banco, e.getMessage());
                fallaPorBanco.putIfAbsent(banco, ResultadoBanco.BANCO_NO_DISPONIBLE);
            }
        }
        List<ResultadoBanco> resultados = new ArrayList<>();
        nuevosPorBanco.forEach((banco, nuevos) -> resultados.add(new ResultadoBanco(banco,
                fallaPorBanco.getOrDefault(banco, ResultadoBanco.COMPLETADA),
                nuevos[0])));
        return sincronizaciones.save(Sincronizacion.terminada(titularId, inicio, reloj.instant(), resultados));
    }

    public Optional<Sincronizacion> buscar(UUID titularId, UUID sincronizacionId) {
        return sincronizaciones.findByIdAndTitularId(sincronizacionId, titularId);
    }

    public Sincronizacion obtener(UUID titularId, UUID sincronizacionId) {
        return buscar(titularId, sincronizacionId)
                .orElseThrow(() -> new RecursoNoEncontradoException("No existe la sincronización " + sincronizacionId));
    }
}
