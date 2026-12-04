package com.clinica.controller;

import com.clinica.dto.CobroRequest;
import com.clinica.dto.FacturaRequest;
import com.clinica.entity.Cita;
import com.clinica.entity.Factura;
import com.clinica.repository.FacturaRepository;
import com.clinica.service.FacturaService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/facturas")
@Tag(name = "Facturación", description = "Caja: cobros y comprobantes (Boleta/Factura)")
@SecurityRequirement(name = "bearerAuth")
@PreAuthorize("hasRole('ADMIN')")
public class FacturaController {

    private final FacturaService facturaService;
    private final FacturaRepository facturaRepository;

    public FacturaController(FacturaService facturaService, FacturaRepository facturaRepository) {
        this.facturaService = facturaService;
        this.facturaRepository = facturaRepository;
    }

    @GetMapping
    @Operation(summary = "Historial de comprobantes (RF14)")
    public List<Factura> listar() {
        return facturaService.listar();
    }

    @GetMapping("/{id}")
    @Operation(summary = "Obtener comprobante")
    public ResponseEntity<Factura> obtener(@PathVariable Integer id) {
        return facturaRepository.findById(id).map(ResponseEntity::ok).orElse(ResponseEntity.notFound().build());
    }

    @GetMapping("/paciente/{pacienteId}")
    @Operation(summary = "Pagos de un paciente")
    public List<Factura> porPaciente(@PathVariable Integer pacienteId) {
        return facturaRepository.findByPacienteIdOrderByFechaEmisionDesc(pacienteId);
    }

    @GetMapping("/citas-facturables")
    @Operation(summary = "Citas sin comprobante vigente (para registrar un cobro)")
    public List<Cita> citasFacturables() {
        return facturaService.citasFacturables();
    }

    @GetMapping("/resumen")
    @Operation(summary = "Resumen de caja (recaudado hoy/mes, por cobrar, por método)")
    public Map<String, Object> resumen() {
        return facturaService.resumen();
    }

    @PostMapping
    @Operation(summary = "Registrar cobro y emitir comprobante (RF12 / RF13)")
    public ResponseEntity<Factura> emitir(@RequestBody FacturaRequest req, Authentication auth) {
        String usuario = auth != null ? auth.getName() : "sistema";
        return ResponseEntity.status(HttpStatus.CREATED).body(facturaService.emitir(req, usuario));
    }

    @PatchMapping("/{id}/cobrar")
    @Operation(summary = "Cobrar un comprobante pendiente")
    public Factura cobrar(@PathVariable Integer id, @RequestBody CobroRequest req) {
        return facturaService.cobrar(id, req);
    }

    @PatchMapping("/{id}/anular")
    @Operation(summary = "Anular un comprobante (no se elimina, queda en historial)")
    public Factura anular(@PathVariable Integer id, @RequestBody CobroRequest req) {
        return facturaService.anular(id, req.getMotivo());
    }
}
