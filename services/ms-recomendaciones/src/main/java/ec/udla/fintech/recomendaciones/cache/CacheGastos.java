package ec.udla.fintech.recomendaciones.cache;

import java.util.Optional;
import java.util.UUID;

import com.fasterxml.jackson.databind.ObjectMapper;
import ec.udla.fintech.recomendaciones.aplicacion.GastosMes;
import ec.udla.fintech.recomendaciones.aplicacion.PropiedadesRecomendaciones;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/**
 * Caché de los gastos por categoría en Redis (Cache-Aside). Cada titular tiene un hash con un campo por mes;
 * cuando llegan datos nuevos o se borran los de un banco, se elimina el hash completo y el siguiente pedido se
 * calcula desde PostgreSQL. Si Redis falla, el servicio sigue sin caché.
 */
@Component
public class CacheGastos {

    static final String PREFIJO = "fm:recomendaciones:gastos:";
    private static final Logger LOG = LoggerFactory.getLogger(CacheGastos.class);

    private final StringRedisTemplate redis;
    private final ObjectMapper json;
    private final PropiedadesRecomendaciones propiedades;

    public CacheGastos(StringRedisTemplate redis, ObjectMapper json, PropiedadesRecomendaciones propiedades) {
        this.redis = redis;
        this.json = json;
        this.propiedades = propiedades;
    }

    public static String clave(UUID titularId) {
        return PREFIJO + titularId;
    }

    public Optional<GastosMes> leer(UUID titularId, String mes) {
        try {
            Object valor = redis.opsForHash().get(clave(titularId), mes);
            return valor == null ? Optional.empty() : Optional.of(json.readValue(valor.toString(), GastosMes.class));
        } catch (Exception e) {
            LOG.warn("No se pudo leer la caché de gastos; se calcula desde la base: {}", e.getMessage());
            return Optional.empty();
        }
    }

    public void guardar(UUID titularId, GastosMes gastos) {
        try {
            redis.opsForHash().put(clave(titularId), gastos.mes(), json.writeValueAsString(gastos));
            redis.expire(clave(titularId), propiedades.cache().ttlGastos());
        } catch (Exception e) {
            LOG.warn("No se pudo guardar la caché de gastos: {}", e.getMessage());
        }
    }

    public void invalidar(UUID titularId) {
        try {
            redis.delete(clave(titularId));
        } catch (Exception e) {
            LOG.warn("No se pudo invalidar la caché de gastos: {}", e.getMessage());
        }
    }
}
