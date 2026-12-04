package com.clinica.exception;

import org.springframework.http.HttpStatus;

/**
 * Error de regla de negocio que se devuelve al frontend con un mensaje claro.
 * Ej.: cruce de horarios (409), datos inválidos (400), registro no encontrado (404).
 */
public class BusinessException extends RuntimeException {

    private final HttpStatus status;
    private final transient Object detalle;

    public BusinessException(HttpStatus status, String mensaje) {
        this(status, mensaje, null);
    }

    public BusinessException(HttpStatus status, String mensaje, Object detalle) {
        super(mensaje);
        this.status = status;
        this.detalle = detalle;
    }

    public HttpStatus getStatus() { return status; }
    public Object getDetalle() { return detalle; }

    public static BusinessException badRequest(String msg) { return new BusinessException(HttpStatus.BAD_REQUEST, msg); }
    public static BusinessException conflict(String msg)   { return new BusinessException(HttpStatus.CONFLICT, msg); }
    public static BusinessException notFound(String msg)   { return new BusinessException(HttpStatus.NOT_FOUND, msg); }
}
