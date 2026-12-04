package com.clinica.repository;

import com.clinica.entity.Medico;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface MedicoRepository extends JpaRepository<Medico, Integer> {
    Optional<Medico> findByUsuarioId(Integer usuarioId);
    Optional<Medico> findByUsuarioEmail(String email);
    List<Medico> findByEspecialidadId(Integer especialidadId);
    boolean existsByNumeroColegioIgnoreCase(String numeroColegio);
    boolean existsByNumeroColegioIgnoreCaseAndIdNot(String numeroColegio, Integer id);
}
