package ec.udla.fintech.cuentas.cache;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;

/** Tiempo que un saldo se considera reciente en Redis antes de volver a consultar al banco. */
@ConfigurationProperties(prefix = "cuentas.cache")
public record PropiedadesCache(@DefaultValue("5m") Duration ttlSaldo) {
}
