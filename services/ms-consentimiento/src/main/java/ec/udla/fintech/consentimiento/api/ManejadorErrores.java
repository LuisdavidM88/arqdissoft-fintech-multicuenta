package ec.udla.fintech.consentimiento.api;

import ec.udla.fintech.consentimiento.aplicacion.ConflictoException;
import ec.udla.fintech.consentimiento.aplicacion.RecursoNoEncontradoException;
import ec.udla.fintech.consentimiento.aplicacion.SinPermisoException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.time.Instant;

/** Traduce las excepciones al esquema Error del contrato. El detalle nunca incluye datos personales. */
@RestControllerAdvice
public class ManejadorErrores {

    @ExceptionHandler(Identidad.NoAutenticadoException.class)
    ResponseEntity<Respuestas.Error> noAutenticado(Exception e, HttpServletRequest peticion) {
        return error(HttpStatus.UNAUTHORIZED, "NO_AUTENTICADO", "Inicia sesión nuevamente.", null, peticion);
    }

    @ExceptionHandler({MethodArgumentNotValidException.class, HttpMessageNotReadableException.class,
            MethodArgumentTypeMismatchException.class, MissingServletRequestParameterException.class,
            IllegalArgumentException.class})
    ResponseEntity<Respuestas.Error> invalida(Exception e, HttpServletRequest peticion) {
        String detalle = e instanceof MethodArgumentNotValidException m && m.getFieldError() != null
                ? m.getFieldError().getField() + ": " + m.getFieldError().getDefaultMessage()
                : e instanceof IllegalArgumentException ? e.getMessage() : "El cuerpo o los parámetros no son válidos";
        return error(HttpStatus.BAD_REQUEST, "SOLICITUD_INVALIDA", "Revisa los datos enviados.", detalle, peticion);
    }

    @ExceptionHandler(SinPermisoException.class)
    ResponseEntity<Respuestas.Error> sinPermiso(SinPermisoException e, HttpServletRequest peticion) {
        return error(HttpStatus.FORBIDDEN, "SIN_PERMISO", e.getMessage(), null, peticion);
    }

    @ExceptionHandler(RecursoNoEncontradoException.class)
    ResponseEntity<Respuestas.Error> noExiste(Exception e, HttpServletRequest peticion) {
        return error(HttpStatus.NOT_FOUND, "NO_EXISTE", "El recurso no existe o no te pertenece.", null, peticion);
    }

    @ExceptionHandler(ConflictoException.class)
    ResponseEntity<Respuestas.Error> conflicto(ConflictoException e, HttpServletRequest peticion) {
        return error(HttpStatus.CONFLICT, e.getCodigo(), e.getMessage(), null, peticion);
    }

    /** Dos peticiones simultáneas chocaron (índice único o versión): el cliente puede reintentar. */
    @ExceptionHandler({DataIntegrityViolationException.class, OptimisticLockingFailureException.class})
    ResponseEntity<Respuestas.Error> concurrencia(Exception e, HttpServletRequest peticion) {
        return error(HttpStatus.CONFLICT, "CONFLICTO", "Otra operación cambió este recurso; intenta de nuevo.", null,
                peticion);
    }

    private static ResponseEntity<Respuestas.Error> error(HttpStatus estado, String codigo, String mensaje, String detalle,
                                                         HttpServletRequest peticion) {
        return ResponseEntity.status(estado).contentType(MediaType.APPLICATION_JSON)
                .body(new Respuestas.Error(codigo, mensaje, detalle, estado.value(), peticion.getRequestURI(),
                        Instant.now()));
    }
}
