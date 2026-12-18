package ec.udla.fintech.recomendaciones.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import ec.udla.fintech.recomendaciones.aplicacion.GastosMes;
import ec.udla.fintech.recomendaciones.dominio.EstadoRecomendacion;
import ec.udla.fintech.recomendaciones.dominio.Estrategia;
import ec.udla.fintech.recomendaciones.persistencia.Recomendacion;
import jakarta.validation.constraints.NotNull;

/** Esquemas del contrato (docs/api/fintech-multicuenta-openapi.yaml) para el grupo Tablero. */
public final class Respuestas {

    private Respuestas() {
    }

    public record Dinero(BigDecimal monto, String moneda) {
    }

    public record RecomendacionRespuesta(UUID id, Estrategia estrategia, String titulo, String descripcion,
                                         Dinero ahorroEstimadoMensual, EstadoRecomendacion estado, Instant generadaEn) {

        public static RecomendacionRespuesta de(Recomendacion r) {
            return new RecomendacionRespuesta(r.getId(), r.getEstrategia(), r.getTitulo(), r.getDescripcion(),
                    new Dinero(r.getAhorroMensual(), r.getMoneda()), r.getEstado(), r.getGeneradaEn());
        }
    }

    public record RecomendacionCambio(@NotNull EstadoRecomendacion estado) {
    }

    public record CategoriaRespuesta(String categoria, Dinero total, BigDecimal porcentaje) {
    }

    public record GastosMesRespuesta(String mes, Dinero total, List<CategoriaRespuesta> categorias) {

        public static GastosMesRespuesta de(GastosMes g) {
            return new GastosMesRespuesta(g.mes(), new Dinero(g.total(), g.moneda()), g.categorias().stream()
                    .map(c -> new CategoriaRespuesta(c.categoria(), new Dinero(c.total(), g.moneda()), c.porcentaje()))
                    .toList());
        }
    }

    public record Error(String codigo, String mensaje, String detalle, int status, String ruta, Instant fecha) {
    }
}
