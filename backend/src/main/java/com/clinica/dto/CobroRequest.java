package com.clinica.dto;

import lombok.Data;
import java.math.BigDecimal;

/** Cobro de un comprobante pendiente o anulación. */
@Data
public class CobroRequest {
    private String metodoPago;
    private BigDecimal montoRecibido;
    private String motivo;
}
