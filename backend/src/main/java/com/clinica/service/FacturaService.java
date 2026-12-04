package com.clinica.service;

import com.clinica.dto.CobroRequest;
import com.clinica.dto.FacturaRequest;
import com.clinica.entity.Cita;
import com.clinica.entity.Factura;
import com.clinica.exception.BusinessException;
import com.clinica.repository.CitaRepository;
import com.clinica.repository.FacturaRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Caja y facturación (Entregable 4 - RF12, RF13, RF14, HU09, HU10).
 * - Cada comprobante se vincula a una cita (atención) del paciente.
 * - Una cita solo puede tener un comprobante vigente (evita cobros duplicados, error < 1%).
 * - Los importes incluyen IGV (18%): subtotal = total / 1.18 ; igv = total - subtotal.
 * - Numeración correlativa por serie: B001 (boletas) y F001 (facturas).
 * - Los comprobantes no se eliminan: se ANULAN con motivo (trazabilidad).
 */
@Service
public class FacturaService {

    public static final String PENDIENTE = "Pendiente";
    public static final String PAGADO = "Pagado";
    public static final String ANULADO = "Anulado";

    public static final String BOLETA = "BOLETA";
    public static final String FACTURA = "FACTURA";

    public static final List<String> METODOS = List.of("Efectivo", "Tarjeta", "Yape/Plin", "Transferencia");
    public static final BigDecimal TASA_IGV = new BigDecimal("0.18");

    private final FacturaRepository facturaRepository;
    private final CitaRepository citaRepository;

    public FacturaService(FacturaRepository facturaRepository, CitaRepository citaRepository) {
        this.facturaRepository = facturaRepository;
        this.citaRepository = citaRepository;
    }

    public List<Factura> listar() {
        return facturaRepository.findAllByOrderByFechaEmisionDescIdDesc();
    }

    /** Citas (agendadas o atendidas) que todavía no tienen un comprobante vigente. */
    public List<Cita> citasFacturables() {
        Set<Integer> conComprobante = facturaRepository.findByEstadoNot(ANULADO).stream()
                .filter(f -> f.getCita() != null)
                .map(f -> f.getCita().getId())
                .collect(Collectors.toSet());
        return citaRepository.findAllByOrderByFechaHoraDesc().stream()
                .filter(c -> CitaService.ESTADOS_ACTIVOS.contains(c.getEstado()))
                .filter(c -> !conComprobante.contains(c.getId()))
                .collect(Collectors.toList());
    }

    @Transactional
    public Factura emitir(FacturaRequest req, String usuario) {
        if (req.getCitaId() == null) throw BusinessException.badRequest("Seleccione la cita/atención que se va a cobrar.");
        Cita cita = citaRepository.findById(req.getCitaId())
                .orElseThrow(() -> BusinessException.notFound("La cita seleccionada no existe."));
        if (!CitaService.ESTADOS_ACTIVOS.contains(cita.getEstado())) {
            throw BusinessException.conflict("No se puede cobrar una cita en estado '" + cita.getEstado() + "'.");
        }
        if (facturaRepository.existsByCitaIdAndEstadoNot(cita.getId(), ANULADO)) {
            throw BusinessException.conflict("Esta cita ya tiene un comprobante emitido. Anúlelo si necesita volver a emitirlo.");
        }

        BigDecimal total = validarImporte(req.getTotal());
        String tipo = req.getTipoComprobante() == null ? BOLETA : req.getTipoComprobante().trim().toUpperCase();
        if (!BOLETA.equals(tipo) && !FACTURA.equals(tipo)) {
            throw BusinessException.badRequest("Tipo de comprobante inválido (BOLETA o FACTURA).");
        }

        Factura f = new Factura();
        f.setCita(cita);
        f.setPaciente(cita.getPaciente());
        f.setTipoComprobante(tipo);

        String doc = req.getDocumentoCliente() == null ? "" : req.getDocumentoCliente().trim();
        if (FACTURA.equals(tipo)) {
            if (!doc.matches("(10|15|17|20)\\d{9}")) {
                throw BusinessException.badRequest("Para emitir FACTURA ingrese un RUC válido de 11 dígitos (empieza con 10 o 20).");
            }
            if (req.getRazonSocial() == null || req.getRazonSocial().isBlank()) {
                throw BusinessException.badRequest("Para emitir FACTURA ingrese la razón social.");
            }
            f.setDocumentoCliente(doc);
            f.setRazonSocial(recortar(req.getRazonSocial().trim(), 150));
        } else {
            if (doc.isEmpty()) doc = cita.getPaciente().getDocumentoIdentidad();
            f.setDocumentoCliente(recortar(doc, 11));
            f.setRazonSocial(recortar(cita.getPaciente().getUsuario().getNombreCompleto(), 150));
        }

        String concepto = req.getConcepto();
        if (concepto == null || concepto.isBlank()) {
            concepto = "Atención de " + cita.getMedico().getEspecialidad().getNombre();
        }
        f.setConcepto(recortar(concepto.trim(), 300));

        f.setTotal(total);
        f.setSubtotal(total.divide(BigDecimal.ONE.add(TASA_IGV), 2, RoundingMode.HALF_UP));
        f.setIgv(total.subtract(f.getSubtotal()));

        String serie = BOLETA.equals(tipo) ? "B001" : "F001";
        f.setSerie(serie);
        f.setNumero(facturaRepository.ultimoNumero(serie) + 1);
        f.setFechaEmision(LocalDateTime.now());
        f.setUsuarioRegistro(recortar(usuario, 150));

        if (Boolean.TRUE.equals(req.getCobrarAhora())) {
            aplicarPago(f, req.getMetodoPago(), req.getMontoRecibido());
        } else {
            f.setEstado(PENDIENTE);
        }
        return facturaRepository.save(f);
    }

    @Transactional
    public Factura cobrar(Integer id, CobroRequest req) {
        Factura f = facturaRepository.findById(id)
                .orElseThrow(() -> BusinessException.notFound("El comprobante no existe."));
        if (!PENDIENTE.equals(f.getEstado())) {
            throw BusinessException.conflict("Solo se pueden cobrar comprobantes pendientes (estado actual: " + f.getEstado() + ").");
        }
        aplicarPago(f, req.getMetodoPago(), req.getMontoRecibido());
        return facturaRepository.save(f);
    }

    @Transactional
    public Factura anular(Integer id, String motivo) {
        Factura f = facturaRepository.findById(id)
                .orElseThrow(() -> BusinessException.notFound("El comprobante no existe."));
        if (ANULADO.equals(f.getEstado())) throw BusinessException.conflict("El comprobante ya está anulado.");
        if (motivo == null || motivo.isBlank()) throw BusinessException.badRequest("Indique el motivo de la anulación.");
        f.setEstado(ANULADO);
        f.setMotivoAnulacion(recortar(motivo.trim(), 250));
        return facturaRepository.save(f);
    }

    /** Resumen de caja para tarjetas del módulo y del dashboard (RF15 / RF16). */
    public Map<String, Object> resumen() {
        LocalDate hoy = LocalDate.now();
        LocalDateTime iniHoy = hoy.atStartOfDay();
        LocalDateTime finHoy = hoy.plusDays(1).atStartOfDay();
        LocalDateTime iniMes = hoy.withDayOfMonth(1).atStartOfDay();

        Map<String, Object> r = new LinkedHashMap<>();
        r.put("recaudadoHoy", facturaRepository.sumaPagadoEntre(iniHoy, finHoy));
        r.put("recaudadoMes", facturaRepository.sumaPagadoEntre(iniMes, finHoy));
        r.put("porCobrar", facturaRepository.sumaPendiente());
        r.put("comprobantesPendientes", facturaRepository.countByEstado(PENDIENTE));
        r.put("comprobantesHoy", facturaRepository
                .countByFechaEmisionGreaterThanEqualAndFechaEmisionLessThanAndEstadoNot(iniHoy, finHoy, ANULADO));
        r.put("anulados", facturaRepository.countByEstado(ANULADO));

        // Recaudación de hoy por método de pago (arqueo de caja)
        Map<String, BigDecimal> porMetodo = new LinkedHashMap<>();
        METODOS.forEach(m -> porMetodo.put(m, BigDecimal.ZERO));
        for (Factura f : facturaRepository.findByEstadoAndFechaPagoGreaterThanEqualAndFechaPagoLessThan(PAGADO, iniHoy, finHoy)) {
            String m = f.getMetodoPago() == null ? "Efectivo" : f.getMetodoPago();
            porMetodo.merge(m, f.getTotal(), BigDecimal::add);
        }
        r.put("porMetodoHoy", porMetodo);

        // Ingresos de los últimos 7 días (para el gráfico del dashboard)
        List<Map<String, Object>> ultimos7 = new ArrayList<>();
        for (int i = 6; i >= 0; i--) {
            LocalDate d = hoy.minusDays(i);
            Map<String, Object> dia = new LinkedHashMap<>();
            dia.put("fecha", d.toString());
            dia.put("total", facturaRepository.sumaPagadoEntre(d.atStartOfDay(), d.plusDays(1).atStartOfDay()));
            ultimos7.add(dia);
        }
        r.put("ingresos7Dias", ultimos7);
        return r;
    }

    // ------------------------------------------------------------------ helpers

    private void aplicarPago(Factura f, String metodo, BigDecimal recibido) {
        if (metodo == null || !METODOS.contains(metodo)) {
            throw BusinessException.badRequest("Seleccione un método de pago válido: " + String.join(", ", METODOS));
        }
        f.setMetodoPago(metodo);
        if ("Efectivo".equals(metodo)) {
            BigDecimal rec = recibido == null ? f.getTotal() : recibido.setScale(2, RoundingMode.HALF_UP);
            if (rec.compareTo(f.getTotal()) < 0) {
                throw BusinessException.badRequest("El monto recibido (S/ " + rec + ") es menor al total a cobrar (S/ " + f.getTotal() + ").");
            }
            f.setMontoRecibido(rec);
            f.setVuelto(rec.subtract(f.getTotal()));
        } else {
            f.setMontoRecibido(f.getTotal());
            f.setVuelto(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
        }
        f.setEstado(PAGADO);
        f.setFechaPago(LocalDateTime.now());
    }

    private BigDecimal validarImporte(BigDecimal total) {
        if (total == null) throw BusinessException.badRequest("Ingrese el importe a cobrar.");
        if (total.compareTo(BigDecimal.ZERO) <= 0) throw BusinessException.badRequest("El importe debe ser mayor a cero.");
        if (total.compareTo(new BigDecimal("99999")) > 0) throw BusinessException.badRequest("El importe es demasiado alto.");
        if (total.stripTrailingZeros().scale() > 2) throw BusinessException.badRequest("El importe solo puede tener 2 decimales.");
        return total.setScale(2, RoundingMode.HALF_UP);
    }

    private String recortar(String s, int max) {
        if (s == null) return null;
        return s.length() > max ? s.substring(0, max) : s;
    }
}
