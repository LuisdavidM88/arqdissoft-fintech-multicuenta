package ec.udla.fintech.recomendaciones.aplicacion;

import java.math.BigDecimal;
import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** Umbrales del motor (application.yml, prefijo recomendaciones). */
@ConfigurationProperties("recomendaciones")
public record PropiedadesRecomendaciones(
        @DefaultValue("30") int ventanaDias,
        @DefaultValue("0.20") BigDecimal metaAhorro,
        @DefaultValue("0.50") BigDecimal fraccionGastoExtraordinario,
        @DefaultValue("100.00") BigDecimal ingresosMinimos,
        @DefaultValue("3") int minimoSuscripciones,
        @DefaultValue("15.00") BigDecimal compraPequenaMaxima,
        @DefaultValue("5") int minimoComprasPequenas,
        @DefaultValue Recalculo recalculo,
        @DefaultValue Cache cache,
        @DefaultValue Retencion retencion) {

    public record Recalculo(@DefaultValue("2000") long intervaloMs, @DefaultValue("20") int lote) {
    }

    public record Cache(@DefaultValue("10m") Duration ttlGastos) {
    }

    public record Retencion(@DefaultValue("90") int dias, @DefaultValue("24") int horasSinConsentimiento,
                            @DefaultValue("0 30 3 * * *") String cron) {
    }
}
