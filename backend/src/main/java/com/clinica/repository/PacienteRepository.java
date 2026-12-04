package com.clinica.repository;

import com.clinica.entity.Paciente;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;
import java.util.Optional;

public interface PacienteRepository extends JpaRepository<Paciente, Integer> {
    Optional<Paciente> findByUsuarioId(Integer usuarioId);
    Optional<Paciente> findByUsuarioEmail(String email);
    boolean existsByDocumentoIdentidad(String documentoIdentidad);
    boolean existsByDocumentoIdentidadAndIdNot(String documentoIdentidad, Integer id);

    @Query("SELECT p FROM Paciente p WHERE " +
           "LOWER(p.usuario.nombreCompleto) LIKE LOWER(CONCAT('%', :q, '%')) OR " +
           "LOWER(p.documentoIdentidad) LIKE LOWER(CONCAT('%', :q, '%')) OR " +
           "LOWER(p.usuario.email) LIKE LOWER(CONCAT('%', :q, '%'))")
    List<Paciente> buscar(@Param("q") String query);
}
