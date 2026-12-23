package ec.udla.fintech.cuentas.api;

import ec.udla.fintech.cuentas.aplicacion.CuentaNoVinculadaException;
import ec.udla.fintech.cuentas.aplicacion.CuentaYaVinculadaException;
import ec.udla.fintech.cuentas.aplicacion.RecursoNoEncontradoException;
import ec.udla.fintech.cuentas.aplicacion.SinConsentimientoException;
import ec.udla.fintech.cuentas.dominio.BancoNoDisponibleException;
import ec.udla.fintech.cuentas.dominio.CuentaNoEncontradaEnBancoException;
import ec.udla.fintech.cuentas.dominio.IntegracionBancariaException;
import ec.udla.fintech.cuentas.seguridad.GestorClavesNoDisponibleException;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.time.Instant;

/** Traduce las excepciones al esquema Error del contrato. Nunca incluye números de cuenta en el detalle. */
@RestControllerAdvice
public class ManejadorErrores {

    private static final Logger LOG = LoggerFactory.getLogger(ManejadorErrores.class);

    @ExceptionHandler(Titular.NoAutenticadoException.class)
    ResponseEntity<Respuestas.Error> noAutenticado(Exception e, HttpServletRequest peticion) {
        return error(HttpStatus.UNAUTHORIZED, "NO_AUTENTICADO", "Inicia sesión nuevamente.", null, peticion);
    }

    @ExceptionHandler({MethodArgumentNotValidException.class, HttpMessageNotReadableException.class,
            MethodArgumentTypeMismatchException.class, IllegalArgumentException.class})
    ResponseEntity<Respuestas.Error> invalida(Exception e, HttpServletRequest peticion) {
        String detalle = e instanceof MethodArgumentNotValidException m && m.getFieldError() != null
                ? m.getFieldError().getField() + ": " + m.getFieldError().getDefaultMessage()
                : e instanceof IllegalArgumentException ? e.getMessage() : "El cuerpo o los parámetros no son válidos";
        return error(HttpStatus.BAD_REQUEST, "SOLICITUD_INVALIDA", "Revisa los datos enviados.", detalle, peticion);
    }

    @ExceptionHandler({CuentaNoVinculadaException.class, RecursoNoEncontradoException.class})
    ResponseEntity<Respuestas.Error> noExiste(Exception e, HttpServletRequest peticion) {
        return error(HttpStatus.NOT_FOUND, "NO_EXISTE", "El recurso no existe o no te pertenece.", null, peticion);
    }

    @ExceptionHandler(CuentaYaVinculadaException.class)
    ResponseEntity<Respuestas.Error> conflicto(Exception e, HttpServletRequest peticion) {
        return error(HttpStatus.CONFLICT, "CUENTA_YA_VINCULADA", "Esa cuenta ya está vinculada.", null, peticion);
    }

    @ExceptionHandler(SinConsentimientoException.class)
    ResponseEntity<Respuestas.Error> sinConsentimiento(SinConsentimientoException e, HttpServletRequest peticion) {
        return error(HttpStatus.UNPROCESSABLE_ENTITY, "SIN_CONSENTIMIENTO",
                "No hay un consentimiento vigente para este banco.", String.valueOf(e.getBanco()), peticion);
    }

    @ExceptionHandler(CuentaNoEncontradaEnBancoException.class)
    ResponseEntity<Respuestas.Error> noProcesable(IntegracionBancariaException e, HttpServletRequest peticion) {
        return error(HttpStatus.UNPROCESSABLE_ENTITY, "CUENTA_NO_ENCONTRADA_EN_BANCO",
                "El banco no reconoce esa cuenta.", String.valueOf(e.getBanco()), peticion);
    }

    @ExceptionHandler(BancoNoDisponibleException.class)
    ResponseEntity<Respuestas.Error> bancoNoDisponible(IntegracionBancariaException e, HttpServletRequest peticion) {
        return error(HttpStatus.SERVICE_UNAVAILABLE, "BANCO_NO_DISPONIBLE",
                "El banco no responde en este momento. Intenta más tarde.", String.valueOf(e.getBanco()), peticion);
    }

    @ExceptionHandler(GestorClavesNoDisponibleException.class)
    ResponseEntity<Respuestas.Error> sinGestorDeClaves(Exception e, HttpServletRequest peticion) {
        LOG.error("No se pudo usar el gestor de claves", e);
        return error(HttpStatus.SERVICE_UNAVAILABLE, "SERVICIO_NO_DISPONIBLE",
                "No podemos completar la operación en este momento. Intenta más tarde.", null, peticion);
    }

    @ExceptionHandler(IntegracionBancariaException.class)
    ResponseEntity<Respuestas.Error> errorBanco(IntegracionBancariaException e, HttpServletRequest peticion) {
        return error(HttpStatus.BAD_GATEWAY, "ERROR_BANCO", "El banco respondió con un error.",
                String.valueOf(e.getBanco()), peticion);
    }

    private static ResponseEntity<Respuestas.Error> error(HttpStatus estado, String codigo, String mensaje, String detalle,
                                                         HttpServletRequest peticion) {
        return ResponseEntity.status(estado).body(new Respuestas.Error(codigo, mensaje, detalle, estado.value(),
                peticion.getRequestURI(), Instant.now()));
    }
}
