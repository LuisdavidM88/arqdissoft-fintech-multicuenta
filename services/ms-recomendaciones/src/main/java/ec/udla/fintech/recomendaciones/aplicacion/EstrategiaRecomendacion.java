package ec.udla.fintech.recomendaciones.aplicacion;

import java.util.List;

/**
 * Patrón Strategy: cada estrategia analiza el periodo por su cuenta y propone cero o más recomendaciones.
 * Agregar una recomendación nueva es agregar una implementación; el motor no cambia.
 */
public interface EstrategiaRecomendacion {

    List<Propuesta> evaluar(Periodo periodo);
}
