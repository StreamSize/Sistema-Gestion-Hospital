package com.clinica.exception;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Traduce cualquier error del backend a un JSON { mensaje, status, ... }
 * para que el frontend muestre un aviso entendible en lugar de quedarse colgado.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<Map<String, Object>> negocio(BusinessException ex) {
        Map<String, Object> body = cuerpo(ex.getStatus(), ex.getMessage());
        if (ex.getDetalle() != null) body.put("detalle", ex.getDetalle());
        return ResponseEntity.status(ex.getStatus()).body(body);
    }

    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<Map<String, Object>> autenticacion(AuthenticationException ex) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(cuerpo(HttpStatus.UNAUTHORIZED, "Credenciales incorrectas. Verifique su email y contraseña."));
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<Map<String, Object>> acceso(AccessDeniedException ex) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(cuerpo(HttpStatus.FORBIDDEN, "No tiene permisos para realizar esta acción."));
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<Map<String, Object>> integridad(DataIntegrityViolationException ex) {
        log.warn("Violación de integridad: {}", ex.getMostSpecificCause().getMessage());
        String causa = String.valueOf(ex.getMostSpecificCause().getMessage()).toLowerCase();
        String msg;
        if (causa.contains("reference") || causa.contains("foreign key")) {
            msg = "No se puede completar la operación porque el registro está relacionado con otros datos (citas o pagos).";
        } else if (causa.contains("duplicate") || causa.contains("unique")) {
            msg = "Ya existe un registro con esos datos (email, documento o número duplicado).";
        } else {
            msg = "Los datos enviados no son válidos para la base de datos.";
        }
        return ResponseEntity.status(HttpStatus.CONFLICT).body(cuerpo(HttpStatus.CONFLICT, msg));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Map<String, Object>> lectura(HttpMessageNotReadableException ex) {
        return ResponseEntity.badRequest()
                .body(cuerpo(HttpStatus.BAD_REQUEST, "Formato de datos inválido. Revise fechas y números."));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, Object>> general(Exception ex) {
        // Errores propios de Spring MVC (404 de rutas, parámetros faltantes, tipos inválidos...)
        if (ex instanceof ErrorResponse er) {
            HttpStatus st = HttpStatus.resolve(er.getStatusCode().value());
            if (st == null) st = HttpStatus.BAD_REQUEST;
            return ResponseEntity.status(st).body(cuerpo(st, "Solicitud inválida: " + ex.getMessage()));
        }
        log.error("Error no controlado", ex);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(cuerpo(HttpStatus.INTERNAL_SERVER_ERROR, "Error interno del servidor: " + ex.getMessage()));
    }

    private Map<String, Object> cuerpo(HttpStatus status, String mensaje) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("status", status.value());
        body.put("mensaje", mensaje);
        body.put("timestamp", LocalDateTime.now().toString());
        return body;
    }
}
