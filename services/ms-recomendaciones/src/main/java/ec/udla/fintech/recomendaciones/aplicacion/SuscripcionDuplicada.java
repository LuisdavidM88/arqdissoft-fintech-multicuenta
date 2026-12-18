package ec.udla.fintech.recomendaciones.aplicacion;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

import ec.udla.fintech.recomendaciones.dominio.Estrategia;
import ec.udla.fintech.recomendaciones.dominio.Montos;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * La misma suscripción se cobra en más de un banco: solo una plataforma multicuenta puede verlo.
 * El ahorro estimado es todo lo que se paga de más, es decir, todos los cobros menos el más caro.
 */
@Component
@Order(1)
public class SuscripcionDuplicada implements EstrategiaRecomendacion {

    private static final String[] NUMEROS = {"", "un", "dos", "tres", "cuatro", "cinco"};

    @Override
    public List<Propuesta> evaluar(Periodo periodo) {
        Map<String, List<MovimientoAnalizado>> porServicio = periodo.debitos().stream()
                .filter(m -> m.servicio() != null)
                .collect(Collectors.groupingBy(MovimientoAnalizado::servicio, TreeMap::new, Collectors.toList()));
        List<Propuesta> propuestas = new ArrayList<>();
        porServicio.forEach((servicio, cobros) -> {
            // El cobro mayor de cada banco representa lo que cuesta allí la suscripción al mes
            Map<String, BigDecimal> porBanco = new TreeMap<>();
            cobros.forEach(c -> porBanco.merge(c.bancoId(), c.monto(), BigDecimal::max));
            if (porBanco.size() < 2) {
                return;
            }
            BigDecimal total = porBanco.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal ahorro = total.subtract(porBanco.values().stream().max(Comparator.naturalOrder()).orElseThrow());
            List<String> detalle = porBanco.entrySet().stream()
                    .map(e -> "en el " + Montos.banco(e.getKey()) + " (" + Montos.usd(e.getValue()) + ")").toList();
            int bancos = porBanco.size();
            propuestas.add(new Propuesta(Estrategia.SUSCRIPCION_DUPLICADA,
                    "SUSCRIPCION_DUPLICADA:" + servicio.toLowerCase(Locale.ROOT),
                    "Pagas " + servicio + " en " + (bancos < NUMEROS.length ? NUMEROS[bancos] : bancos) + " bancos",
                    "Este mes se cobró " + servicio + " " + Montos.lista(detalle) + ". Si es la misma suscripción, "
                            + "quédate con una y ahorras " + Montos.usd(ahorro) + " al mes.",
                    ahorro));
        });
        return propuestas;
    }
}
