package ec.udla.fintech.recomendaciones.aplicacion;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

import ec.udla.fintech.recomendaciones.dominio.Estrategia;
import ec.udla.fintech.recomendaciones.dominio.Montos;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Meta de ahorro del 20 % de los ingresos (regla 50/30/20). Los débitos mayores que la mitad de los ingresos se
 * tratan como gastos extraordinarios y no cuentan, para que una compra puntual no distorsione el mes.
 * <ul>
 *   <li>Si el titular ahorra menos de la meta, indica cuánto recortar al mes.</li>
 *   <li>Si ya la alcanza, propone separar la meta apenas recibe sus ingresos.</li>
 * </ul>
 */
@Component
@Order(3)
public class MetaAhorro implements EstrategiaRecomendacion {

    private final PropiedadesRecomendaciones propiedades;

    public MetaAhorro(PropiedadesRecomendaciones propiedades) {
        this.propiedades = propiedades;
    }

    @Override
    public List<Propuesta> evaluar(Periodo periodo) {
        BigDecimal ingresos = periodo.ingresos();
        if (ingresos.compareTo(propiedades.ingresosMinimos()) < 0) {
            return List.of();
        }
        BigDecimal limiteExtraordinario = ingresos.multiply(propiedades.fraccionGastoExtraordinario());
        List<MovimientoAnalizado> extraordinarios = periodo.debitos().stream()
                .filter(m -> m.monto().compareTo(limiteExtraordinario) > 0).toList();
        BigDecimal gastos = Periodo.total(periodo.debitos()).subtract(Periodo.total(extraordinarios));
        BigDecimal ahorro = ingresos.subtract(gastos);
        BigDecimal meta = ingresos.multiply(propiedades.metaAhorro()).setScale(2, RoundingMode.HALF_UP);
        String porcentajeMeta = Montos.porcentaje(propiedades.metaAhorro());

        String resumen = "En los últimos " + propiedades.ventanaDias() + " días ingresaron " + Montos.usd(ingresos)
                + " y gastaste " + Montos.usd(gastos) + sinContar(extraordinarios);
        String clave = "META_AHORRO:" + porcentajeMeta.replace(" %", "");
        if (ahorro.compareTo(meta) < 0) {
            BigDecimal falta = meta.subtract(ahorro.max(BigDecimal.ZERO));
            return List.of(new Propuesta(Estrategia.META_AHORRO, clave,
                    "Te faltan " + Montos.usd(falta) + " para ahorrar el " + porcentajeMeta + " de tus ingresos",
                    resumen + ". Recortar " + Montos.usd(falta) + " al mes en gastos variables te lleva a la meta de "
                            + Montos.usd(meta) + ".",
                    falta));
        }
        BigDecimal tasa = ahorro.divide(ingresos, 4, RoundingMode.HALF_UP);
        return List.of(new Propuesta(Estrategia.META_AHORRO, clave,
                "Separa " + Montos.usd(meta) + " apenas recibas tus ingresos",
                resumen + ", así que te quedaron " + Montos.usd(ahorro) + " (" + Montos.porcentaje(tasa) + "). "
                        + "Programar una transferencia automática del " + porcentajeMeta + " a una cuenta de ahorros "
                        + "asegura ese dinero antes de gastarlo.",
                meta));
    }

    private static String sinContar(List<MovimientoAnalizado> extraordinarios) {
        if (extraordinarios.isEmpty()) {
            return "";
        }
        BigDecimal total = Periodo.total(extraordinarios);
        return extraordinarios.size() == 1
                ? " (sin contar un gasto extraordinario de " + Montos.usd(total) + ")"
                : " (sin contar " + extraordinarios.size() + " gastos extraordinarios por " + Montos.usd(total) + ")";
    }
}
