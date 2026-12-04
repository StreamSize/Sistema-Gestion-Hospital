package com.clinica.controller;

import com.clinica.repository.*;
import com.clinica.service.CitaService;
import com.clinica.service.FacturaService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Indicadores del panel administrativo (RF15 / RF16 / HU11).
 * Se calculan en cada consulta directamente desde la base de datos,
 * por lo que siempre coinciden con los registros existentes.
 */
@RestController
@RequestMapping("/api/dashboard")
@Tag(name = "Dashboard", description = "Métricas generales del sistema")
@SecurityRequirement(name = "bearerAuth")
public class DashboardController {

    private final PacienteRepository pacienteRepository;
    private final CitaRepository citaRepository;
    private final MedicoRepository medicoRepository;
    private final FacturaService facturaService;

    public DashboardController(PacienteRepository pacienteRepository,
                               CitaRepository citaRepository,
                               MedicoRepository medicoRepository,
                               FacturaService facturaService) {
        this.pacienteRepository = pacienteRepository;
        this.citaRepository = citaRepository;
        this.medicoRepository = medicoRepository;
        this.facturaService = facturaService;
    }

    @GetMapping("/stats")
    @Operation(summary = "Estadísticas generales del sistema")
    public Map<String, Object> stats(Authentication auth) {
        LocalDate hoy = LocalDate.now();
        LocalDateTime ini = hoy.atStartOfDay();
        LocalDateTime fin = hoy.atTime(23, 59, 59);

        Map<String, Object> r = new LinkedHashMap<>();
        r.put("totalPacientes", pacienteRepository.count());
        r.put("totalMedicos", medicoRepository.count());
        r.put("totalCitas", citaRepository.count());
        r.put("citasHoy", citaRepository.countByFechaHoraBetweenAndEstadoNot(ini, fin, CitaService.CANCELADA));
        r.put("citasAgendadas", citaRepository.countByEstado(CitaService.AGENDADA));
        r.put("citasAsistidas", citaRepository.countByEstado(CitaService.ASISTIO));
        r.put("citasCanceladas", citaRepository.countByEstado(CitaService.CANCELADA));
        r.put("citasNoAsistio", citaRepository.countByEstado(CitaService.NO_SE_PRESENTO));

        // Indicadores de caja solo para el administrador (RNF02)
        boolean esAdmin = auth != null && auth.getAuthorities().stream()
                .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
        if (esAdmin) {
            r.put("finanzas", facturaService.resumen());
        }
        r.put("actualizado", LocalDateTime.now().toString());
        return r;
    }
}
