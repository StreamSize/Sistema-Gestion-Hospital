package com.clinica.controller;

import com.clinica.dto.CitaRequest;
import com.clinica.entity.Cita;
import com.clinica.repository.CitaRepository;
import com.clinica.service.CitaService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/citas")
@Tag(name = "Citas", description = "Gestión de citas médicas")
@SecurityRequirement(name = "bearerAuth")
public class CitaController {

    private final CitaRepository citaRepository;
    private final CitaService citaService;

    public CitaController(CitaRepository citaRepository, CitaService citaService) {
        this.citaRepository = citaRepository;
        this.citaService = citaService;
    }

    /**
     * Lista de citas según el rol (RF11 / HU08 / RNF02):
     * ADMIN ve todas, MEDICO solo su agenda, PACIENTE solo sus citas.
     */
    @GetMapping
    @Operation(summary = "Listar citas (filtradas según el rol del usuario)")
    public List<Cita> listar(Authentication auth) {
        if (tieneRol(auth, "ROLE_MEDICO")) {
            return citaRepository.findByMedicoUsuarioEmailOrderByFechaHoraDesc(auth.getName());
        }
        if (tieneRol(auth, "ROLE_PACIENTE")) {
            return citaRepository.findByPacienteUsuarioEmailOrderByFechaHoraDesc(auth.getName());
        }
        return citaRepository.findAllByOrderByFechaHoraDesc();
    }

    @GetMapping("/{id}")
    @Operation(summary = "Obtener cita por ID")
    public ResponseEntity<Cita> obtener(@PathVariable Integer id) {
        return citaRepository.findById(id)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @GetMapping("/estado/{estado}")
    @PreAuthorize("hasAnyRole('ADMIN','MEDICO')")
    @Operation(summary = "Filtrar citas por estado")
    public List<Cita> porEstado(@PathVariable String estado) {
        return citaRepository.findByEstado(estado);
    }

    @GetMapping("/hoy")
    @PreAuthorize("hasAnyRole('ADMIN','MEDICO')")
    @Operation(summary = "Citas programadas para hoy")
    public List<Cita> hoy() {
        LocalDate hoy = LocalDate.now();
        return citaRepository.findCitasHoy(hoy.atStartOfDay(), hoy.atTime(23, 59, 59));
    }

    @GetMapping("/paciente/{pacienteId}")
    @PreAuthorize("hasAnyRole('ADMIN','MEDICO')")
    @Operation(summary = "Historial de citas de un paciente (RF10)")
    public List<Cita> porPaciente(@PathVariable Integer pacienteId) {
        return citaRepository.findByPacienteIdOrderByFechaHoraDesc(pacienteId);
    }

    @GetMapping("/medico/{medicoId}")
    @PreAuthorize("hasAnyRole('ADMIN','MEDICO')")
    @Operation(summary = "Agenda de un profesional (RF11)")
    public List<Cita> porMedico(@PathVariable Integer medicoId) {
        return citaRepository.findByMedicoIdOrderByFechaHoraDesc(medicoId);
    }

    @GetMapping("/disponibilidad")
    @PreAuthorize("hasAnyRole('ADMIN','MEDICO')")
    @Operation(summary = "Verificar si un horario está libre (RF07 / HU05)")
    public Map<String, Object> disponibilidad(
            @RequestParam Integer medicoId,
            @RequestParam(required = false) Integer pacienteId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime fechaHora,
            @RequestParam(defaultValue = "30") Integer duracionMin,
            @RequestParam(required = false) Integer excluirId) {
        return citaService.consultarDisponibilidad(medicoId, pacienteId, fechaHora, duracionMin, excluirId);
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN','MEDICO')")
    @Operation(summary = "Agendar nueva cita (valida cruces de horario)")
    public ResponseEntity<Cita> crear(@RequestBody CitaRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(citaService.crear(req));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','MEDICO')")
    @Operation(summary = "Reprogramar / modificar cita (valida cruces de horario)")
    public Cita actualizar(@PathVariable Integer id, @RequestBody CitaRequest req) {
        return citaService.actualizar(id, req);
    }

    @PatchMapping("/{id}/estado")
    @PreAuthorize("hasAnyRole('ADMIN','MEDICO')")
    @Operation(summary = "Cambiar estado de una cita")
    public Cita cambiarEstado(@PathVariable Integer id, @RequestBody Map<String, String> body) {
        return citaService.cambiarEstado(id, body.get("estado"));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Eliminar cita")
    public ResponseEntity<Void> eliminar(@PathVariable Integer id) {
        citaService.eliminar(id);
        return ResponseEntity.noContent().build();
    }

    private boolean tieneRol(Authentication auth, String rol) {
        if (auth == null) return false;
        for (GrantedAuthority a : auth.getAuthorities()) {
            if (rol.equals(a.getAuthority())) return true;
        }
        return false;
    }
}
