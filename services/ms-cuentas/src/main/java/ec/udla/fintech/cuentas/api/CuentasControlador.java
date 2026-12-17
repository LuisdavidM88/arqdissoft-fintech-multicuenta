package ec.udla.fintech.cuentas.api;

import ec.udla.fintech.cuentas.aplicacion.SaldoConsultado;
import ec.udla.fintech.cuentas.aplicacion.ServicioCuentas;
import ec.udla.fintech.cuentas.aplicacion.ServicioSaldos;
import ec.udla.fintech.cuentas.dominio.Dinero;
import ec.udla.fintech.cuentas.persistencia.CuentaVinculada;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.net.URI;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/v1/cuentas")
public class CuentasControlador {

    private final ServicioCuentas servicioCuentas;
    private final ServicioSaldos servicioSaldos;

    public CuentasControlador(ServicioCuentas servicioCuentas, ServicioSaldos servicioSaldos) {
        this.servicioCuentas = servicioCuentas;
        this.servicioSaldos = servicioSaldos;
    }

    /** Cuentas del titular con su saldo y el saldo consolidado (en USD). */
    @GetMapping
    public Respuestas.ResumenCuentas listar(@RequestHeader(name = Titular.CABECERA, required = false) String titular) {
        List<Respuestas.Cuenta> cuentas = servicioCuentas.listar(Titular.desde(titular)).stream()
                .map(c -> Respuestas.Cuenta.de(c, servicioSaldos.consultar(c)))
                .toList();
        BigDecimal total = cuentas.stream()
                .filter(c -> "USD".equals(c.saldo().moneda()))
                .map(c -> c.saldo().monto())
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return new Respuestas.ResumenCuentas(new Dinero(total, "USD"), cuentas);
    }

    @PostMapping
    public ResponseEntity<Respuestas.Cuenta> vincular(
            @RequestHeader(name = Titular.CABECERA, required = false) String titular,
            @Valid @RequestBody Respuestas.CuentaVincular solicitud) {
        CuentaVinculada cuenta = servicioCuentas.vincular(Titular.desde(titular), solicitud.bancoId(),
                solicitud.numeroCuenta(), solicitud.alias());
        SaldoConsultado saldo = servicioSaldos.consultar(cuenta);
        return ResponseEntity.created(URI.create("/v1/cuentas/" + cuenta.getId()))
                .body(Respuestas.Cuenta.de(cuenta, saldo));
    }

    @GetMapping("/{cuentaId}")
    public Respuestas.Cuenta obtener(@RequestHeader(name = Titular.CABECERA, required = false) String titular,
                                     @PathVariable UUID cuentaId) {
        CuentaVinculada cuenta = servicioCuentas.obtener(Titular.desde(titular), cuentaId);
        return Respuestas.Cuenta.de(cuenta, servicioSaldos.consultar(cuenta));
    }

    @DeleteMapping("/{cuentaId}")
    public ResponseEntity<Void> desvincular(@RequestHeader(name = Titular.CABECERA, required = false) String titular,
                                            @PathVariable UUID cuentaId) {
        servicioCuentas.desvincular(Titular.desde(titular), cuentaId);
        return ResponseEntity.noContent().build();
    }
}
