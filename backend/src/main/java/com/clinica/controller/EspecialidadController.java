package com.clinica.controller;

import com.clinica.entity.Especialidad;
import com.clinica.exception.BusinessException;
import com.clinica.repository.EspecialidadRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/especialidades")
@Tag(name = "Especialidades", description = "Catálogo de especialidades")
@SecurityRequirement(name = "bearerAuth")
public class EspecialidadController {

    private final EspecialidadRepository repo;

    public EspecialidadController(EspecialidadRepository repo) {
        this.repo = repo;
    }

    @GetMapping
    @Operation(summary = "Listar especialidades")
    public List<Especialidad> listar() {
        return repo.findAllByOrderByNombreAsc();
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Registrar especialidad")
    public ResponseEntity<Especialidad> crear(@RequestBody Especialidad e) {
        if (e.getNombre() == null || e.getNombre().isBlank()) throw BusinessException.badRequest("Ingrese el nombre de la especialidad.");
        if (repo.findFirstByNombreIgnoreCase(e.getNombre().trim()).isPresent()) {
            throw BusinessException.conflict("La especialidad ya existe.");
        }
        e.setId(null);
        e.setNombre(e.getNombre().trim());
        return ResponseEntity.status(HttpStatus.CREATED).body(repo.save(e));
    }
}
