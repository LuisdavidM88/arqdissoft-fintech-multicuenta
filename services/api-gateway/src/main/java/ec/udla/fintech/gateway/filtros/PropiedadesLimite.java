package ec.udla.fintech.gateway.filtros;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/** Límites por usuario (algoritmo token bucket): peticiones por segundo sostenidas y ráfaga máxima. */
@Validated
@ConfigurationProperties(prefix = "gateway.limite")
public record PropiedadesLimite(@NotNull @Valid Cubo general, @NotNull @Valid Cubo sincronizacion,
                                @NotNull @Valid Cubo inicioDeSesion) {

    public record Cubo(@Min(1) int porSegundo, @Min(1) int rafaga) {
    }
}
