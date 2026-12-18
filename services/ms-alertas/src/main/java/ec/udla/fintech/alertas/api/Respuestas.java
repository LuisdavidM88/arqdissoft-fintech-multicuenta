package ec.udla.fintech.alertas.api;

import ec.udla.fintech.alertas.dominio.TipoRegla;
import ec.udla.fintech.alertas.persistencia.Alerta;
import ec.udla.fintech.alertas.persistencia.Dispositivo;
import ec.udla.fintech.alertas.persistencia.Regla;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.UUID;

/** Cuerpos de petición y respuesta con los nombres del contrato publicado en SwaggerHub. */
public final class Respuestas {

    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm");

    private Respuestas() {
    }

    public record Dinero(BigDecimal monto, String moneda) {
    }

    public record AlertaRespuesta(UUID id, UUID movimientoId, UUID reglaId, String bancoId, String motivo,
                                  Dinero importe, String comercio, Instant fechaMovimiento, Instant creadaEn,
                                  boolean leida, boolean reconocida) {

        public static AlertaRespuesta de(Alerta a) {
            return new AlertaRespuesta(a.getId(), a.getMovimientoId(), a.getReglaId(), a.getBancoId(), a.getMotivo(),
                    new Dinero(a.getMonto(), a.getMoneda()), a.getComercio(), a.getFechaMovimiento(), a.getCreadaEn(),
                    a.isLeida(), a.isReconocida());
        }
    }

    public record AlertaCambio(Boolean leida, Boolean reconocida) {
    }

    public record DispositivoCrear(@NotNull @Pattern(regexp = "android|ios") String plataforma,
                                   @NotNull @Size(min = 1, max = 200) String tokenPush) {
    }

    public record DispositivoRespuesta(UUID id, String plataforma, Instant registradoEn) {

        public static DispositivoRespuesta de(Dispositivo d) {
            return new DispositivoRespuesta(d.getId(), d.getPlataforma(), d.getRegistradoEn());
        }
    }

    public record ReglaCrear(@NotNull TipoRegla tipo, BigDecimal montoMaximo,
                             @Pattern(regexp = "^[0-2][0-9]:[0-5][0-9]$") String horaDesde,
                             @Pattern(regexp = "^[0-2][0-9]:[0-5][0-9]$") String horaHasta,
                             @NotEmpty List<String> canales, Boolean activa) {
    }

    public record ReglaRespuesta(UUID id, TipoRegla tipo, BigDecimal montoMaximo, String horaDesde, String horaHasta,
                                 List<String> canales, boolean activa) {

        public static ReglaRespuesta de(Regla r) {
            return new ReglaRespuesta(r.getId(), r.getTipo(), r.getMontoMaximo(),
                    r.getHoraDesde() == null ? null : HORA.format(r.getHoraDesde()),
                    r.getHoraHasta() == null ? null : HORA.format(r.getHoraHasta()), r.getCanales(), r.isActiva());
        }
    }

    public record Error(String codigo, String mensaje, String detalle, int status, String ruta, Instant fecha) {
    }
}
