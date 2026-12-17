package ec.udla.fintech.consentimiento.api;

import ec.udla.fintech.consentimiento.aplicacion.DatosTitular;
import ec.udla.fintech.consentimiento.aplicacion.ServicioAuditoria;
import ec.udla.fintech.consentimiento.aplicacion.ServicioSolicitudes;
import ec.udla.fintech.consentimiento.aplicacion.ServicioTitular;
import ec.udla.fintech.consentimiento.aplicacion.Usuario;
import ec.udla.fintech.consentimiento.dominio.EstadoSolicitud;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Derechos del titular (LOPDP): acceso, portabilidad, rectificación, eliminación, oposición y auditoría. */
@RestController
@RequestMapping("/v1/titular")
public class TitularControlador {

    static final String CABECERA_DATOS_PARCIALES = "X-Datos-Parciales";
    private static final MediaType CSV = new MediaType("text", "csv", java.nio.charset.StandardCharsets.UTF_8);

    private final ServicioTitular titulares;
    private final ServicioSolicitudes solicitudes;
    private final ServicioAuditoria auditoria;

    public TitularControlador(ServicioTitular titulares, ServicioSolicitudes solicitudes, ServicioAuditoria auditoria) {
        this.titulares = titulares;
        this.solicitudes = solicitudes;
        this.auditoria = auditoria;
    }

    /** Acceso (formato=json) y portabilidad (formato=csv). */
    @GetMapping("/datos")
    public ResponseEntity<?> datos(@RequestHeader(name = Identidad.CABECERA_TITULAR, required = false) String titular,
                                   @RequestHeader(name = Identidad.CABECERA_ROL, required = false) String rol,
                                   @RequestParam(defaultValue = "json") String formato) {
        Usuario usuario = Identidad.desde(titular, rol);
        boolean csv = switch (formato.toLowerCase()) {
            case "json" -> false;
            case "csv" -> true;
            default -> throw new IllegalArgumentException("formato debe ser json o csv");
        };
        DatosTitular datos = titulares.consultar(usuario, csv);
        ResponseEntity.BodyBuilder respuesta = ResponseEntity.ok();
        if (!datos.completos()) {
            respuesta.header(CABECERA_DATOS_PARCIALES, "cuentas");
        }
        if (csv) {
            return respuesta.contentType(CSV)
                    .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"mis-datos.csv\"")
                    .body(ExportadorCsv.exportar(datos));
        }
        return respuesta.contentType(MediaType.APPLICATION_JSON).body(Respuestas.DatosTitularRespuesta.de(datos));
    }

    /** Rectificación de los datos de contacto. */
    @PatchMapping("/datos")
    public ResponseEntity<Respuestas.DatosTitularRespuesta> rectificar(
            @RequestHeader(name = Identidad.CABECERA_TITULAR, required = false) String titular,
            @RequestHeader(name = Identidad.CABECERA_ROL, required = false) String rol,
            @Valid @RequestBody Respuestas.DatosTitularCambio cambio) {
        Usuario usuario = Identidad.desde(titular, rol);
        titulares.rectificar(usuario, cambio.nombre(), cambio.correo(), cambio.telefono());
        DatosTitular datos = titulares.armar(usuario);
        ResponseEntity.BodyBuilder respuesta = ResponseEntity.ok();
        if (!datos.completos()) {
            respuesta.header(CABECERA_DATOS_PARCIALES, "cuentas");
        }
        return respuesta.body(Respuestas.DatosTitularRespuesta.de(datos));
    }

    @GetMapping("/solicitudes")
    public List<Respuestas.SolicitudRespuesta> listarSolicitudes(
            @RequestHeader(name = Identidad.CABECERA_TITULAR, required = false) String titular,
            @RequestHeader(name = Identidad.CABECERA_ROL, required = false) String rol,
            @RequestParam(required = false) EstadoSolicitud estado,
            @RequestParam(defaultValue = "1") int pagina,
            @RequestParam(defaultValue = "25") int tamanoPagina) {
        return solicitudes.listar(Identidad.desde(titular, rol), estado, pagina, tamanoPagina).stream()
                .map(Respuestas.SolicitudRespuesta::de).toList();
    }

    @PostMapping("/solicitudes")
    public ResponseEntity<Respuestas.SolicitudRespuesta> crearSolicitud(
            @RequestHeader(name = Identidad.CABECERA_TITULAR, required = false) String titular,
            @RequestHeader(name = Identidad.CABECERA_ROL, required = false) String rol,
            @RequestHeader(name = Identidad.CABECERA_IDEMPOTENCIA, required = false) String llave,
            @Valid @RequestBody Respuestas.SolicitudCrear solicitud) {
        var creada = solicitudes.crear(Identidad.desde(titular, rol), solicitud.tipo(), solicitud.motivo(),
                Identidad.llave(llave));
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(Respuestas.SolicitudRespuesta.de(creada));
    }

    /** Solo el rol soporte. */
    @PatchMapping("/solicitudes/{solicitudId}")
    public Respuestas.SolicitudRespuesta atenderSolicitud(
            @RequestHeader(name = Identidad.CABECERA_TITULAR, required = false) String titular,
            @RequestHeader(name = Identidad.CABECERA_ROL, required = false) String rol,
            @PathVariable UUID solicitudId,
            @Valid @RequestBody Respuestas.SolicitudAtender cambio) {
        return Respuestas.SolicitudRespuesta.de(solicitudes.atender(Identidad.desde(titular, rol), solicitudId,
                cambio.estado(), cambio.respuesta()));
    }

    @GetMapping("/auditoria")
    public List<Respuestas.RegistroAuditoriaRespuesta> auditoria(
            @RequestHeader(name = Identidad.CABECERA_TITULAR, required = false) String titular,
            @RequestHeader(name = Identidad.CABECERA_ROL, required = false) String rol,
            @RequestParam(required = false) UUID titularId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
            @RequestParam(defaultValue = "1") int pagina,
            @RequestParam(defaultValue = "25") int tamanoPagina) {
        return auditoria.consultar(Identidad.desde(titular, rol), titularId, desde, hasta, pagina, tamanoPagina)
                .stream().map(Respuestas.RegistroAuditoriaRespuesta::de).toList();
    }
}
