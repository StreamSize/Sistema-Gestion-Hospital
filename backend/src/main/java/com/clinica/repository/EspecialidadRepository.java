package com.clinica.repository;

import com.clinica.entity.Especialidad;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface EspecialidadRepository extends JpaRepository<Especialidad, Integer> {
    Optional<Especialidad> findFirstByNombreIgnoreCase(String nombre);
    List<Especialidad> findAllByOrderByNombreAsc();
}
