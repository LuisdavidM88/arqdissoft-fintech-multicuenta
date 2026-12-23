package ec.udla.fintech.cuentas.aplicacion;

import ec.udla.fintech.cuentas.persistencia.LlaveIdempotencia;
import ec.udla.fintech.cuentas.persistencia.LlaveIdempotenciaRepositorio;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Repetir una petición con la misma cabecera Idempotency-Key devuelve el recurso que creó la primera. Dos peticiones al
 * mismo tiempo las resuelven los índices únicos de cuentas y movimientos.
 */
@Component
public class Idempotencia {

    private final LlaveIdempotenciaRepositorio llaves;
    private final Clock reloj;

    public Idempotencia(LlaveIdempotenciaRepositorio llaves, Clock reloj) {
        this.llaves = llaves;
        this.reloj = reloj;
    }

    public <T> T ejecutar(UUID titularId, String operacion, UUID llave, Function<UUID, Optional<T>> buscar,
                          Supplier<T> accion, Function<T, UUID> identificador) {
        if (llave == null) {
            return accion.get();
        }
        UUID id = LlaveIdempotencia.identificador(titularId, operacion, llave);
        Optional<T> original = llaves.findById(id).flatMap(l -> buscar.apply(l.getRecursoId()));
        if (original.isPresent()) {
            return original.get();
        }
        T resultado = accion.get();
        llaves.save(LlaveIdempotencia.de(id, identificador.apply(resultado), reloj.instant()));
        return resultado;
    }
}
