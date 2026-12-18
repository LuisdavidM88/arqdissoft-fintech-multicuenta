package ec.udla.fintech.recomendaciones.aplicacion;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import ec.udla.fintech.recomendaciones.dominio.Categoria;
import ec.udla.fintech.recomendaciones.dominio.Estrategia;
import ec.udla.fintech.recomendaciones.dominio.Montos;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Gastos que se repiten cada mes y pasan desapercibidos:
 * <ul>
 *   <li>varias suscripciones: el ahorro mínimo es cancelar la más barata;</li>
 *   <li>muchas compras pequeñas en categorías discrecionales ("gastos hormiga"): reducirlas a la mitad.</li>
 * </ul>
 */
@Component
@Order(2)
public class GastoRecurrente implements EstrategiaRecomendacion {

    private static final Map<Categoria, String> NOMBRES = Map.of(
            Categoria.RESTAURANTES, "comida",
            Categoria.TRANSPORTE, "transporte",
            Categoria.ENTRETENIMIENTO, "entretenimiento",
            Categoria.COMPRAS, "compras",
            Categoria.BIENESTAR, "bienestar",
            Categoria.SUSCRIPCIONES, "suscripciones");

    private final PropiedadesRecomendaciones propiedades;

    public GastoRecurrente(PropiedadesRecomendaciones propiedades) {
        this.propiedades = propiedades;
    }

    @Override
    public List<Propuesta> evaluar(Periodo periodo) {
        List<Propuesta> propuestas = new ArrayList<>();
        suscripciones(periodo, propuestas);
        comprasPequenas(periodo, propuestas);
        return propuestas;
    }

    private void suscripciones(Periodo periodo, List<Propuesta> propuestas) {
        List<MovimientoAnalizado> cobros = periodo.debitos().stream().filter(m -> m.servicio() != null).toList();
        Map<String, BigDecimal> precio = new TreeMap<>();
        cobros.forEach(c -> precio.merge(c.servicio(), c.monto(), BigDecimal::min));
        if (precio.size() < propiedades.minimoSuscripciones()) {
            return;
        }
        BigDecimal total = Periodo.total(cobros);
        Map.Entry<String, BigDecimal> masBarata = precio.entrySet().stream()
                .min(Map.Entry.comparingByValue()).orElseThrow();
        propuestas.add(new Propuesta(Estrategia.GASTO_RECURRENTE, "GASTO_RECURRENTE:suscripciones",
                "Tienes " + precio.size() + " suscripciones que suman " + Montos.usd(total) + " al mes",
                "Cada mes se cobran " + Montos.lista(List.copyOf(precio.keySet())) + " (" + cobros.size() + " cobros). "
                        + "Revisa cuáles usas de verdad: cancelar solo " + masBarata.getKey() + " ya te ahorra "
                        + Montos.usd(masBarata.getValue()) + " al mes.",
                masBarata.getValue()));
    }

    private void comprasPequenas(Periodo periodo, List<Propuesta> propuestas) {
        List<MovimientoAnalizado> pequenas = periodo.debitos().stream()
                .filter(m -> m.categoria().esDiscrecional() && m.servicio() == null)
                .filter(m -> m.monto().compareTo(propiedades.compraPequenaMaxima()) < 0)
                .toList();
        if (pequenas.size() < propiedades.minimoComprasPequenas()) {
            return;
        }
        BigDecimal total = Periodo.total(pequenas);
        BigDecimal ahorro = total.divide(BigDecimal.TWO, 2, RoundingMode.HALF_UP);
        List<String> categorias = pequenas.stream().map(MovimientoAnalizado::categoria).distinct()
                .sorted(Comparator.naturalOrder()).map(NOMBRES::get).toList();
        propuestas.add(new Propuesta(Estrategia.GASTO_RECURRENTE, "GASTO_RECURRENTE:compras-pequenas",
                pequenas.size() + " compras pequeñas suman " + Montos.usd(total),
                "En los últimos " + propiedades.ventanaDias() + " días hiciste " + pequenas.size()
                        + " compras de menos de " + Montos.usd(propiedades.compraPequenaMaxima()) + " en "
                        + Montos.lista(categorias) + ". Reducirlas a la mitad te ahorra unos " + Montos.usd(ahorro)
                        + " al mes.",
                ahorro));
    }
}
