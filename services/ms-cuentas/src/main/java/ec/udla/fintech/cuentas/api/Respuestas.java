package ec.udla.fintech.cuentas.api;

import ec.udla.fintech.cuentas.aplicacion.FuenteSaldo;
import ec.udla.fintech.cuentas.aplicacion.SaldoConsultado;
import ec.udla.fintech.cuentas.dominio.BancoId;
import ec.udla.fintech.cuentas.dominio.Dinero;
import ec.udla.fintech.cuentas.dominio.TipoCuenta;
import ec.udla.fintech.cuentas.dominio.TipoMovimiento;
import ec.udla.fintech.cuentas.persistencia.CuentaVinculada;
import ec.udla.fintech.cuentas.persistencia.EstadoSincronizacion;
import ec.udla.fintech.cuentas.persistencia.MovimientoRegistrado;
import ec.udla.fintech.cuentas.persistencia.ResultadoBanco;
import ec.udla.fintech.cuentas.persistencia.Sincronizacion;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Cuerpos de petición y respuesta, con los mismos nombres que el contrato publicado en SwaggerHub. */
public final class Respuestas {

    private Respuestas() {
    }

    public record CuentaVincular(
            @NotNull BancoId bancoId,
            @NotNull @Pattern(regexp = "^[0-9]{10,20}$") String numeroCuenta,
            @Size(max = 40) String alias) {
    }

    public record Cuenta(UUID id, BancoId bancoId, TipoCuenta tipo, String numeroEnmascarado, String alias, Dinero saldo,
                  FuenteSaldo fuenteSaldo, boolean esReciente, Instant saldoObtenidoEn, Instant vinculadaEn) {

        public static Cuenta de(CuentaVinculada c, SaldoConsultado s) {
            return new Cuenta(c.getId(), c.getBancoId(), c.getTipo(), c.getNumeroEnmascarado(), c.getAlias(),
                    s.saldo(), s.fuente(), s.esReciente(), s.obtenidoEn(), c.getVinculadaEn());
        }
    }

    public record ResumenCuentas(Dinero saldoConsolidado, List<Cuenta> cuentas) {
    }

    public record Movimiento(UUID id, UUID cuentaId, BancoId bancoId, Instant fecha, TipoMovimiento tipo, Dinero importe,
                      String descripcion, String comercio, String categoria) {

        public static Movimiento de(MovimientoRegistrado m) {
            return new Movimiento(m.getId(), m.getCuentaId(), m.getBancoId(), m.getFecha(), m.getTipo(),
                    m.getImporte(), m.getDescripcion(), m.getComercio(), null);
        }
    }

    public record PaginaMovimientos(int pagina, int tamanoPagina, long total, List<Movimiento> elementos) {
    }

    public record SincronizacionCrear(List<BancoId> bancos) {
    }

    public record SincronizacionRespuesta(UUID id, EstadoSincronizacion estado, Instant iniciadaEn, Instant terminadaEn,
                                   List<ResultadoBanco> bancos) {

        public static SincronizacionRespuesta de(Sincronizacion s) {
            return new SincronizacionRespuesta(s.getId(), s.getEstado(), s.getIniciadaEn(), s.getTerminadaEn(),
                    s.getBancos());
        }
    }

    public record Error(String codigo, String mensaje, String detalle, int status, String ruta, Instant fecha) {
    }
}
