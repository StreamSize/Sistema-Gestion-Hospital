package com.clinica.dto;

import lombok.Data;
import java.math.BigDecimal;

/** Registro de un cobro / emisión de comprobante (RF12 / RF13 / HU09 / HU10). */
@Data
public class FacturaRequest {
    private Integer citaId;
    /** BOLETA o FACTURA */
    private String tipoComprobante;
    private String concepto;
    /** Importe total con IGV incluido */
    private BigDecimal total;
    /** true = se cobra en el momento; false = queda "Pendiente" (por cobrar) */
    private Boolean cobrarAhora;
    /** Efectivo, Tarjeta, Yape/Plin, Transferencia */
    private String metodoPago;
    private BigDecimal montoRecibido;
    /** DNI (boleta) o RUC (factura) */
    private String documentoCliente;
    private String razonSocial;
}
