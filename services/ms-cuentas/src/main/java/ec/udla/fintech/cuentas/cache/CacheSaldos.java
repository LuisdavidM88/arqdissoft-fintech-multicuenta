package ec.udla.fintech.cuentas.cache;

import ec.udla.fintech.cuentas.dominio.Dinero;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * Caché del saldo de cada cuenta en Redis (patrón Cache-Aside). La clave expira sola al cumplir el TTL.
 * Si Redis falla, el servicio sigue funcionando sin caché: los errores se registran y no se propagan.
 * Solo se guarda el importe, nunca el número de cuenta.
 */
@Component
public class CacheSaldos {

    static final String PREFIJO = "fm:cuentas:saldo:";
    private static final Logger LOG = LoggerFactory.getLogger(CacheSaldos.class);

    private final StringRedisTemplate redis;
    private final PropiedadesCache propiedades;

    public CacheSaldos(StringRedisTemplate redis, PropiedadesCache propiedades) {
        this.redis = redis;
        this.propiedades = propiedades;
    }

    public static String clave(UUID cuentaId) {
        return PREFIJO + cuentaId;
    }

    public void guardar(UUID cuentaId, Dinero saldo, Instant obtenidoEn) {
        String valor = saldo.monto().toPlainString() + ";" + saldo.moneda() + ";" + obtenidoEn;
        try {
            redis.opsForValue().set(clave(cuentaId), valor, propiedades.ttlSaldo());
        } catch (RuntimeException e) {
            LOG.warn("No se pudo guardar el saldo en Redis; se continúa sin caché: {}", e.getMessage());
        }
    }

    public Optional<SaldoEnCache> leer(UUID cuentaId) {
        try {
            String valor = redis.opsForValue().get(clave(cuentaId));
            if (valor == null) {
                return Optional.empty();
            }
            String[] partes = valor.split(";");
            return Optional.of(new SaldoEnCache(new Dinero(new BigDecimal(partes[0]), partes[1]), Instant.parse(partes[2])));
        } catch (RuntimeException e) {
            LOG.warn("No se pudo leer el saldo de Redis; se consulta al banco: {}", e.getMessage());
            return Optional.empty();
        }
    }

    public void borrar(UUID cuentaId) {
        try {
            redis.delete(clave(cuentaId));
        } catch (RuntimeException e) {
            LOG.warn("No se pudo borrar el saldo de Redis: {}", e.getMessage());
        }
    }
}
