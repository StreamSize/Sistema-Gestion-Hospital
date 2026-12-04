package com.clinica.entity;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Comprobante de pago (Boleta / Factura) - Módulo de Caja y Facturación (Entregable 4).
 * Usa la tabla "facturacion" del script original; las columnas adicionales
 * se agregan automáticamente con src/main/resources/schema.sql.
 */
@Entity
@Table(name = "facturacion")
@Data @NoArgsConstructor @AllArgsConstructor
public class Factura {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "paciente_id", nullable = false)
    private Paciente paciente;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "cita_id")
    private Cita cita;

    /** Importe total cobrado (incluye IGV). */
    @Column(name = "monto", nullable = false, precision = 10, scale = 2)
    private BigDecimal total;

    /** Pendiente / Pagado / Anulado (valores permitidos por el CHECK de la tabla). */
    @Column(length = 20)
    private String estado;

    /** Concepto del servicio. */
    @Column(name = "descripcion", length = 300)
    private String concepto;

    @Column(name = "fecha_emision")
    private LocalDateTime fechaEmision;

    @Column(name = "tipo_comprobante", length = 10)
    private String tipoComprobante;

    @Column(length = 4)
    private String serie;

    private Integer numero;

    @Column(precision = 10, scale = 2)
    private BigDecimal subtotal;

    @Column(precision = 10, scale = 2)
    private BigDecimal igv;

    @Column(name = "metodo_pago", length = 20)
    private String metodoPago;

    @Column(name = "monto_recibido", precision = 10, scale = 2)
    private BigDecimal montoRecibido;

    @Column(precision = 10, scale = 2)
    private BigDecimal vuelto;

    @Column(name = "documento_cliente", length = 11)
    private String documentoCliente;

    @Column(name = "razon_social", length = 150)
    private String razonSocial;

    @Column(name = "fecha_pago")
    private LocalDateTime fechaPago;

    @Column(name = "motivo_anulacion", length = 250)
    private String motivoAnulacion;

    @Column(name = "usuario_registro", length = 150)
    private String usuarioRegistro;

    /** Ej.: B001-00000012 */
    @Transient
    public String getNumeroComprobante() {
        if (serie == null || numero == null) return "FAC-" + String.format("%06d", id == null ? 0 : id);
        return serie + "-" + String.format("%08d", numero);
    }
}
