package ec.udla.fintech.detector;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.math.BigDecimal;
import java.time.LocalTime;

@ConfigurationProperties(prefix = "detector")
public record PropiedadesDetector(
        @DefaultValue("3.0") BigDecimal factorAtipico,
        @DefaultValue("3") int minimoDebitos,
        @DefaultValue("1000.00") BigDecimal montoElevado,
        @DefaultValue("00:00") LocalTime horaNocturnaDesde,
        @DefaultValue("05:00") LocalTime horaNocturnaHasta) {
}
