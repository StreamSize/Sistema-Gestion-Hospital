package com.clinica.controller;

import com.clinica.dto.MedicoRequest;
import com.clinica.entity.Especialidad;
import com.clinica.entity.Medico;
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

import java.time.LocalDateTime;
import java.util.List;

@RestController
@RequestMapping("/api/medicos")
@Tag(name = "Médicos", description = "Gestión de profesionales médicos")
@SecurityRequirement(name = "bearerAuth")
public class MedicoController {

    public static final String PASSWORD_POR_DEFECTO = "Clinica2024";

    private final MedicoRepository medicoRepository;
    private final EspecialidadRepository especialidadRepository;
    private final UsuarioRepository usuarioRepository;
    private final RolRepository rolRepository;
    private final CitaRepository citaRepository;
    private final PasswordEncoder passwordEncoder;

    public MedicoController(MedicoRepository medicoRepository, EspecialidadRepository especialidadRepository,
                            UsuarioRepository usuarioRepository, RolRepository rolRepository,
                            CitaRepository citaRepository, PasswordEncoder passwordEncoder) {
        this.medicoRepository = medicoRepository;
        this.especialidadRepository = especialidadRepository;
        this.usuarioRepository = usuarioRepository;
        this.rolRepository = rolRepository;
        this.citaRepository = citaRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @GetMapping
    @Operation(summary = "Listar todos los médicos")
    public List<Medico> listar() {
        return medicoRepository.findAll();
    }

    @GetMapping("/{id}")
    @Operation(summary = "Obtener médico por ID")
    public ResponseEntity<Medico> obtener(@PathVariable Integer id) {
        return medicoRepository.findById(id)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    @Operation(summary = "Registrar nuevo médico (crea también su cuenta de usuario con rol MEDICO)")
    public ResponseEntity<Medico> crear(@RequestBody MedicoRequest req) {
        validar(req, null, null);

        Usuario usuario = new Usuario();
        usuario.setNombreCompleto(req.getNombreCompleto().trim());
        usuario.setEmail(req.getEmail().trim().toLowerCase());
        String pass = (req.getPassword() == null || req.getPassword().isBlank()) ? PASSWORD_POR_DEFECTO : req.getPassword();
        if (pass.length() < 6) throw BusinessException.badRequest("La contraseña debe tener al menos 6 caracteres.");
        usuario.setPasswordHash(passwordEncoder.encode(pass));
        usuario.setRol(rolRepository.findByNombre("MEDICO")
                .orElseThrow(() -> BusinessException.notFound("No existe el rol MEDICO en la base de datos.")));
        usuario.setActivo(true);
        usuario.setCreatedAt(LocalDateTime.now());
        usuarioRepository.save(usuario);

        Medico medico = new Medico();
        medico.setUsuario(usuario);
        medico.setEspecialidad(obtenerOCrearEspecialidad(req.getEspecialidad()));
        medico.setNumeroColegio(req.getNumeroColegio().trim().toUpperCase());
        medico.setTelefono(vacioANull(req.getTelefono()));
        return ResponseEntity.status(HttpStatus.CREATED).body(medicoRepository.save(medico));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    @Operation(summary = "Actualizar datos del médico")
    public Medico actualizar(@PathVariable Integer id, @RequestBody MedicoRequest req) {
        Medico m = medicoRepository.findById(id)
                .orElseThrow(() -> BusinessException.notFound("El médico no existe."));
        validar(req, m.getUsuario().getId(), m.getId());

        Usuario u = m.getUsuario();
        u.setNombreCompleto(req.getNombreCompleto().trim());
        u.setEmail(req.getEmail().trim().toLowerCase());
        if (req.getPassword() != null && !req.getPassword().isBlank()) {
            if (req.getPassword().length() < 6) throw BusinessException.badRequest("La contraseña debe tener al menos 6 caracteres.");
            u.setPasswordHash(passwordEncoder.encode(req.getPassword()));
        }
        usuarioRepository.save(u);

        m.setEspecialidad(obtenerOCrearEspecialidad(req.getEspecialidad()));
        m.setNumeroColegio(req.getNumeroColegio().trim().toUpperCase());
        m.setTelefono(vacioANull(req.getTelefono()));
        return medicoRepository.save(m);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    @Operation(summary = "Eliminar médico (solo si no tiene citas registradas)")
    public ResponseEntity<Void> eliminar(@PathVariable Integer id) {
        Medico m = medicoRepository.findById(id)
                .orElseThrow(() -> BusinessException.notFound("El médico no existe."));
        if (citaRepository.existsByMedicoId(id)) {
            throw BusinessException.conflict("No se puede eliminar: el profesional tiene citas registradas en su agenda.");
        }
        Usuario u = m.getUsuario();
        medicoRepository.delete(m);
        medicoRepository.flush();
        usuarioRepository.delete(u);
        return ResponseEntity.noContent().build();
    }

    // ------------------------------------------------------------------

    private void validar(MedicoRequest req, Integer usuarioId, Integer medicoId) {
        if (req.getNombreCompleto() == null || req.getNombreCompleto().trim().length() < 3) {
            throw BusinessException.badRequest("Ingrese el nombre completo del profesional.");
        }
        if (req.getEmail() == null || !req.getEmail().trim().matches("^[\\w.+-]+@[\\w-]+(\\.[\\w-]+)+$")) {
            throw BusinessException.badRequest("Ingrese un email válido.");
        }
        if (req.getEspecialidad() == null || req.getEspecialidad().isBlank()) {
            throw BusinessException.badRequest("Seleccione o escriba una especialidad.");
        }
        if (req.getNumeroColegio() == null || req.getNumeroColegio().isBlank()) {
            throw BusinessException.badRequest("Ingrese el número de colegiatura.");
        }
        if (req.getTelefono() != null && !req.getTelefono().isBlank() && !req.getTelefono().trim().matches("[0-9+ ]{6,20}")) {
            throw BusinessException.badRequest("El teléfono solo puede contener números (6 a 20 dígitos).");
        }
        String email = req.getEmail().trim();
        boolean emailDuplicado = usuarioId == null
                ? usuarioRepository.existsByEmailIgnoreCase(email)
                : usuarioRepository.existsByEmailIgnoreCaseAndIdNot(email, usuarioId);
        if (emailDuplicado) throw BusinessException.conflict("Ya existe un usuario registrado con el email " + email + ".");

        String col = req.getNumeroColegio().trim();
        boolean colDuplicado = medicoId == null
                ? medicoRepository.existsByNumeroColegioIgnoreCase(col)
                : medicoRepository.existsByNumeroColegioIgnoreCaseAndIdNot(col, medicoId);
        if (colDuplicado) throw BusinessException.conflict("Ya existe un profesional con el número de colegiatura " + col + ".");
    }

    private Especialidad obtenerOCrearEspecialidad(String nombre) {
        String n = nombre.trim();
        return especialidadRepository.findFirstByNombreIgnoreCase(n).orElseGet(() -> {
            Especialidad e = new Especialidad();
            e.setNombre(n);
            return especialidadRepository.save(e);
        });
    }

    private String vacioANull(String s) {
        return (s == null || s.isBlank()) ? null : s.trim();
    }
}
