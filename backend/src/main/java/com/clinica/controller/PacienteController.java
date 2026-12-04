package com.clinica.controller;

import com.clinica.dto.PacienteRequest;
import com.clinica.entity.Paciente;
import com.clinica.entity.Usuario;
import com.clinica.exception.BusinessException;
import com.clinica.repository.*;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

@RestController
@RequestMapping("/api/pacientes")
@Tag(name = "Pacientes", description = "CRUD de pacientes")
@SecurityRequirement(name = "bearerAuth")
@PreAuthorize("hasAnyRole('ADMIN','MEDICO')")
public class PacienteController {

    public static final String PASSWORD_POR_DEFECTO = "Clinica2024";
    private static final Set<String> SEXOS = Set.of("Masculino", "Femenino", "Otro");

    private final PacienteRepository pacienteRepository;
    private final UsuarioRepository usuarioRepository;
    private final RolRepository rolRepository;
    private final CitaRepository citaRepository;
    private final FacturaRepository facturaRepository;
    private final PasswordEncoder passwordEncoder;

    public PacienteController(PacienteRepository pacienteRepository, UsuarioRepository usuarioRepository,
                              RolRepository rolRepository, CitaRepository citaRepository,
                              FacturaRepository facturaRepository, PasswordEncoder passwordEncoder) {
        this.pacienteRepository = pacienteRepository;
        this.usuarioRepository = usuarioRepository;
        this.rolRepository = rolRepository;
        this.citaRepository = citaRepository;
        this.facturaRepository = facturaRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @GetMapping
    @Operation(summary = "Listar todos los pacientes")
    public List<Paciente> listar() {
        return pacienteRepository.findAll();
    }

    @GetMapping("/{id}")
    @Operation(summary = "Obtener paciente por ID")
    public ResponseEntity<Paciente> obtener(@PathVariable Integer id) {
        return pacienteRepository.findById(id)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @GetMapping("/buscar")
    @Operation(summary = "Buscar pacientes por nombre, documento o email")
    public List<Paciente> buscar(@RequestParam String q) {
        return pacienteRepository.buscar(q.trim());
    }

    @PostMapping
    @Transactional
    @Operation(summary = "Registrar paciente (RF03) - crea también su cuenta de usuario")
    public ResponseEntity<Paciente> crear(@RequestBody PacienteRequest req) {
        validar(req, null, null);

        Usuario usuario = new Usuario();
        usuario.setNombreCompleto(req.getNombreCompleto().trim());
        usuario.setEmail(req.getEmail().trim().toLowerCase());
        usuario.setPasswordHash(passwordEncoder.encode(PASSWORD_POR_DEFECTO));
        usuario.setRol(rolRepository.findByNombre("PACIENTE")
                .orElseThrow(() -> BusinessException.notFound("No existe el rol PACIENTE en la base de datos.")));
        usuario.setActivo(true);
        usuario.setCreatedAt(LocalDateTime.now());
        usuarioRepository.save(usuario);

        Paciente paciente = new Paciente();
        paciente.setUsuario(usuario);
        copiar(req, paciente);
        return ResponseEntity.status(HttpStatus.CREATED).body(pacienteRepository.save(paciente));
    }

    @PutMapping("/{id}")
    @Transactional
    @Operation(summary = "Actualizar paciente (RF04)")
    public Paciente actualizar(@PathVariable Integer id, @RequestBody PacienteRequest req) {
        Paciente p = pacienteRepository.findById(id)
                .orElseThrow(() -> BusinessException.notFound("El paciente no existe."));
        validar(req, p.getUsuario().getId(), p.getId());

        Usuario u = p.getUsuario();
        u.setNombreCompleto(req.getNombreCompleto().trim());
        u.setEmail(req.getEmail().trim().toLowerCase());
        usuarioRepository.save(u);

        copiar(req, p);
        return pacienteRepository.save(p);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    @Operation(summary = "Eliminar paciente (solo si no tiene citas ni pagos)")
    public ResponseEntity<Void> eliminar(@PathVariable Integer id) {
        Paciente p = pacienteRepository.findById(id)
                .orElseThrow(() -> BusinessException.notFound("El paciente no existe."));
        if (citaRepository.existsByPacienteId(id) || facturaRepository.existsByPacienteId(id)) {
            throw BusinessException.conflict("No se puede eliminar: el paciente tiene citas o pagos registrados (historial clínico).");
        }
        Usuario u = p.getUsuario();
        pacienteRepository.delete(p);
        pacienteRepository.flush();
        usuarioRepository.delete(u);
        return ResponseEntity.noContent().build();
    }

    // ------------------------------------------------------------------

    private void copiar(PacienteRequest req, Paciente p) {
        p.setDocumentoIdentidad(req.getDocumentoIdentidad().trim().toUpperCase());
        p.setFechaNacimiento(req.getFechaNacimiento());
        p.setSexo(req.getSexo());
        p.setGrupoSanguineo(vacioANull(req.getGrupoSanguineo()));
        p.setTelefono(vacioANull(req.getTelefono()));
        p.setDireccion(vacioANull(req.getDireccion()));
        p.setAlergiasConocidas(vacioANull(req.getAlergiasConocidas()));
        p.setHistorialResumen(vacioANull(req.getHistorialResumen()));
    }

    private void validar(PacienteRequest req, Integer usuarioId, Integer pacienteId) {
        if (req.getNombreCompleto() == null || req.getNombreCompleto().trim().length() < 3) {
            throw BusinessException.badRequest("Ingrese el nombre completo del paciente.");
        }
        if (req.getEmail() == null || !req.getEmail().trim().matches("^[\\w.+-]+@[\\w-]+(\\.[\\w-]+)+$")) {
            throw BusinessException.badRequest("Ingrese un email válido.");
        }
        if (req.getDocumentoIdentidad() == null || !req.getDocumentoIdentidad().trim().matches("[A-Za-z0-9]{8,12}")) {
            throw BusinessException.badRequest("El documento de identidad debe tener entre 8 y 12 caracteres (DNI: 8 dígitos).");
        }
        if (req.getFechaNacimiento() == null) throw BusinessException.badRequest("Ingrese la fecha de nacimiento.");
        if (req.getFechaNacimiento().isAfter(LocalDate.now())) {
            throw BusinessException.badRequest("La fecha de nacimiento no puede ser futura.");
        }
        if (req.getFechaNacimiento().isBefore(LocalDate.now().minusYears(120))) {
            throw BusinessException.badRequest("La fecha de nacimiento no es válida.");
        }
        if (req.getSexo() == null || !SEXOS.contains(req.getSexo())) {
            throw BusinessException.badRequest("Seleccione el sexo (Masculino, Femenino u Otro).");
        }
        if (req.getTelefono() != null && !req.getTelefono().isBlank() && !req.getTelefono().trim().matches("[0-9+ ]{6,20}")) {
            throw BusinessException.badRequest("El teléfono solo puede contener números (6 a 20 dígitos).");
        }

        String email = req.getEmail().trim();
        boolean emailDup = usuarioId == null
                ? usuarioRepository.existsByEmailIgnoreCase(email)
                : usuarioRepository.existsByEmailIgnoreCaseAndIdNot(email, usuarioId);
        if (emailDup) throw BusinessException.conflict("Ya existe un usuario registrado con el email " + email + ".");

        String doc = req.getDocumentoIdentidad().trim().toUpperCase();
        boolean docDup = pacienteId == null
                ? pacienteRepository.existsByDocumentoIdentidad(doc)
                : pacienteRepository.existsByDocumentoIdentidadAndIdNot(doc, pacienteId);
        if (docDup) throw BusinessException.conflict("Ya existe un paciente con el documento " + doc + ".");
    }

    private String vacioANull(String s) {
        return (s == null || s.isBlank()) ? null : s.trim();
    }
}
