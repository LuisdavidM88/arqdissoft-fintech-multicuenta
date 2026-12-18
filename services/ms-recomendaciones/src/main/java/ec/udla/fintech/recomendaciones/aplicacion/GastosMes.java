package ec.udla.fintech.recomendaciones.aplicacion;

import java.math.BigDecimal;
import java.util.List;

/** Gastos de un mes por categoría (esquema GastosMes del contrato). */
public record GastosMes(String mes, BigDecimal total, String moneda, List<CategoriaGasto> categorias) {

    public record CategoriaGasto(String categoria, BigDecimal total, BigDecimal porcentaje) {
    }
}
