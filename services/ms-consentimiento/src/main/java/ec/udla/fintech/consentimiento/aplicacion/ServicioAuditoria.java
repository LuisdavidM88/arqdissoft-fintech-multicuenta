package ec.udla.fintech.consentimiento.aplicacion;

import ec.udla.fintech.consentimiento.dominio.AccionAuditoria;
import ec.udla.fintech.consentimiento.dominio.Finalidad;
import ec.udla.fintech.consentimiento.eventos.EventoDatosEliminados;
import ec.udla.fintech.consentimiento.persistencia.RegistroAuditoria;
import ec.udla.fintech.consentimiento.persistencia.RegistroAuditoriaRepositorio;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Registro de accesos y cambios sobre los datos de cada titular (LOPDP: responsabilidad proactiva). */
@Service
public class ServicioAuditoria {

    public static final String ACTOR_SISTEMA = "sistema";
    public static final String ACTOR_SERVICIO_CUENTAS = "servicio-cuentas";

    private static final LocalDate DESDE_SIEMPRE = LocalDate.of(2000, 1, 1);
    private static final LocalDate HASTA_SIEMPRE = LocalDate.of(9999, 1, 1);

    private final RegistroAuditoriaRepositorio registros;
    private final Clock reloj;

    public ServicioAuditoria(RegistroAuditoriaRepositorio registros, Clock reloj) {
        this.registros = registros;
        this.reloj = reloj;
    }

    @Transactional
    public void registrar(UUID titularId, String actor, AccionAuditoria accion, String recurso, Finalidad finalidad,
                          String detalle) {
        registros.save(RegistroAuditoria.de(UUID.randomUUID(), titularId, actor, accion, recurso, finalidad, detalle,
                reloj.instant()));
    }

    /** Idempotente: el identificador del registro es el del evento, así un duplicado no se registra dos veces. */
    @Transactional
    public boolean registrarEliminacionDeCuentas(EventoDatosEliminados evento) {
        if (registros.existsById(evento.idEvento())) {
            return false;
        }
        String movimientos = cantidad(evento.movimientosEliminados(), "movimiento", "movimientos");
        String detalle = evento.soloMovimientos()
                ? "Eliminados: " + movimientos + "; las cuentas se conservan con el alcance SALDOS"
                : "Eliminados: " + cantidad(evento.cuentasEliminadas(), "cuenta", "cuentas") + " y " + movimientos;
        Instant fecha = evento.ocurridoEn() != null ? evento.ocurridoEn() : reloj.instant();
        registros.save(RegistroAuditoria.de(evento.idEvento(), evento.titularId(), ACTOR_SERVICIO_CUENTAS,
                AccionAuditoria.ELIMINACION, "cuentas/" + evento.bancoId(), null, detalle, fecha));
        return true;
    }

    static String cantidad(int n, String singular, String plural) {
        return n + " " + (n == 1 ? singular : plural);
    }

    /**
     * El cliente ve solo su propia auditoría. El analista de soporte debe indicar el titular, y su consulta
     * también queda registrada.
     */
    @Transactional
    public List<RegistroAuditoria> consultar(Usuario usuario, UUID titularId, LocalDate desde, LocalDate hasta,
                                             int pagina, int tamanoPagina) {
        UUID objetivo;
        if (usuario.esSoporte()) {
            if (titularId == null) {
                throw new IllegalArgumentException("titularId es obligatorio para el rol soporte");
            }
            objetivo = titularId;
        } else {
            if (titularId != null && !titularId.equals(usuario.id())) {
                throw new SinPermisoException("Solo puedes consultar tu propia auditoría.");
            }
            objetivo = usuario.id();
        }
        LocalDate inicio = desde != null ? desde : DESDE_SIEMPRE;
        LocalDate fin = hasta != null ? hasta : HASTA_SIEMPRE;
        if (!inicio.isBefore(fin)) {
            throw new IllegalArgumentException("La fecha inicial debe ser anterior a la final");
        }
        List<RegistroAuditoria> resultado = registros
                .findByTitularIdAndFechaGreaterThanEqualAndFechaLessThanOrderByFechaDesc(objetivo,
                        Fechas.inicioDelDia(inicio), Fechas.inicioDelDia(fin), Paginacion.de(pagina, tamanoPagina))
                .getContent();
        if (usuario.esSoporte()) {
            registrar(objetivo, usuario.actor(), AccionAuditoria.CONSULTA, "auditoria", null, null);
        }
        return resultado;
    }
}
