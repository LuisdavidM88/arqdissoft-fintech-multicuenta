package ec.udla.fintech.cuentas.integracion;

import ec.udla.fintech.cuentas.dominio.BancoId;

import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Contexto del patrón Strategy: recibe todos los adaptadores registrados y entrega el que corresponde al
 * banco de la cuenta. Agregar un banco nuevo es crear otro adaptador, sin tocar esta
 * clase. Se registra en ConfiguracionAdaptadores con los adaptadores ya protegidos.
 */
public class SelectorAdaptadorBanco {

    private final Map<BancoId, AdaptadorBanco> adaptadores = new EnumMap<>(BancoId.class);

    public SelectorAdaptadorBanco(List<AdaptadorBanco> disponibles) {
        for (AdaptadorBanco adaptador : disponibles) {
            AdaptadorBanco anterior = adaptadores.putIfAbsent(adaptador.banco(), adaptador);
            if (anterior != null) {
                throw new IllegalStateException("Hay dos adaptadores para " + adaptador.banco());
            }
        }
    }

    public AdaptadorBanco para(BancoId banco) {
        AdaptadorBanco adaptador = adaptadores.get(banco);
        if (adaptador == null) {
            throw new IllegalArgumentException("No hay un adaptador registrado para " + banco);
        }
        return adaptador;
    }

    public Set<BancoId> bancosSoportados() {
        return Collections.unmodifiableSet(adaptadores.keySet());
    }
}
