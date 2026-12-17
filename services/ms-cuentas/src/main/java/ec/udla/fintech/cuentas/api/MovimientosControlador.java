package ec.udla.fintech.cuentas.api;

import ec.udla.fintech.cuentas.aplicacion.ServicioCuentas;
import ec.udla.fintech.cuentas.dominio.BancoId;
import ec.udla.fintech.cuentas.dominio.TipoMovimiento;
import ec.udla.fintech.cuentas.persistencia.CuentaVinculada;
import ec.udla.fintech.cuentas.persistencia.MovimientoRegistrado;
import ec.udla.fintech.cuentas.persistencia.MovimientoRegistradoRepositorio;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;

/** Movimientos del titular, del más reciente al más antiguo. Las fechas se interpretan en hora de Ecuador. */
@RestController
public class MovimientosControlador {

    private static final ZoneId ZONA = ZoneId.of("America/Guayaquil");
    private static final LocalDate INICIO_POR_DEFECTO = LocalDate.of(2000, 1, 1);
    private static final LocalDate FIN_POR_DEFECTO = LocalDate.of(2100, 1, 1);

    private final ServicioCuentas servicioCuentas;
    private final MovimientoRegistradoRepositorio movimientos;

    public MovimientosControlador(ServicioCuentas servicioCuentas, MovimientoRegistradoRepositorio movimientos) {
        this.servicioCuentas = servicioCuentas;
        this.movimientos = movimientos;
    }

    @GetMapping("/v1/cuentas/{cuentaId}/movimientos")
    public Respuestas.PaginaMovimientos deCuenta(
            @RequestHeader(name = Titular.CABECERA, required = false) String titular,
            @PathVariable UUID cuentaId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
            @RequestParam(defaultValue = "1") int pagina,
            @RequestParam(defaultValue = "25") int tamanoPagina) {
        CuentaVinculada cuenta = servicioCuentas.obtener(Titular.desde(titular), cuentaId);
        return buscar(List.of(cuenta.getId()), desde, hasta, null, null, pagina, tamanoPagina);
    }

    @GetMapping("/v1/movimientos")
    public Respuestas.PaginaMovimientos deTitular(
            @RequestHeader(name = Titular.CABECERA, required = false) String titular,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
            @RequestParam(required = false) BancoId bancoId,
            @RequestParam(required = false) TipoMovimiento tipo,
            @RequestParam(defaultValue = "1") int pagina,
            @RequestParam(defaultValue = "25") int tamanoPagina) {
        List<UUID> cuentas = servicioCuentas.listar(Titular.desde(titular)).stream().map(CuentaVinculada::getId).toList();
        return buscar(cuentas, desde, hasta, bancoId, tipo, pagina, tamanoPagina);
    }

    private Respuestas.PaginaMovimientos buscar(List<UUID> cuentas, LocalDate desde, LocalDate hasta, BancoId banco,
                                                TipoMovimiento tipo, int pagina, int tamanoPagina) {
        if (pagina < 1 || tamanoPagina < 1 || tamanoPagina > 100) {
            throw new IllegalArgumentException("pagina debe ser >= 1 y tamanoPagina debe estar entre 1 y 100");
        }
        LocalDate inicio = desde != null ? desde : INICIO_POR_DEFECTO;
        LocalDate fin = hasta != null ? hasta : FIN_POR_DEFECTO;
        if (!inicio.isBefore(fin)) {
            throw new IllegalArgumentException("La fecha inicial debe ser anterior a la final");
        }
        if (cuentas.isEmpty()) {
            return new Respuestas.PaginaMovimientos(pagina, tamanoPagina, 0, List.of());
        }
        Collection<BancoId> bancos = banco != null ? List.of(banco) : EnumSet.allOf(BancoId.class);
        Collection<TipoMovimiento> tipos = tipo != null ? List.of(tipo) : EnumSet.allOf(TipoMovimiento.class);
        Page<MovimientoRegistrado> resultado = movimientos.buscar(cuentas, instante(inicio), instante(fin), bancos, tipos,
                PageRequest.of(pagina - 1, tamanoPagina));
        return new Respuestas.PaginaMovimientos(pagina, tamanoPagina, resultado.getTotalElements(),
                resultado.getContent().stream().map(Respuestas.Movimiento::de).toList());
    }

    private static Instant instante(LocalDate fecha) {
        return fecha.atStartOfDay(ZONA).toInstant();
    }
}
