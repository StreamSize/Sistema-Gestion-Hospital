package com.clinica.repository;

import com.clinica.entity.Cita;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

public interface CitaRepository extends JpaRepository<Cita, Integer> {
    List<Cita> findAllByOrderByFechaHoraDesc();
    List<Cita> findByPacienteIdOrderByFechaHoraDesc(Integer pacienteId);
    List<Cita> findByMedicoIdOrderByFechaHoraDesc(Integer medicoId);
    List<Cita> findByEstado(String estado);

    List<Cita> findByMedicoUsuarioEmailOrderByFechaHoraDesc(String email);
    List<Cita> findByPacienteUsuarioEmailOrderByFechaHoraDesc(String email);

    @Query("SELECT c FROM Cita c WHERE c.fechaHora BETWEEN :inicio AND :fin ORDER BY c.fechaHora")
    List<Cita> findCitasHoy(@Param("inicio") LocalDateTime inicio, @Param("fin") LocalDateTime fin);

    /** Citas activas de un profesional dentro de una ventana de tiempo (para validar cruces - RF07). */
    @Query("SELECT c FROM Cita c WHERE c.medico.id = :medicoId AND c.estado IN :estados " +
           "AND c.fechaHora >= :desde AND c.fechaHora < :hasta ORDER BY c.fechaHora")
    List<Cita> findActivasMedicoEntre(@Param("medicoId") Integer medicoId,
                                      @Param("estados") Collection<String> estados,
                                      @Param("desde") LocalDateTime desde,
                                      @Param("hasta") LocalDateTime hasta);

    /** Citas activas de un paciente dentro de una ventana (un paciente no puede estar en dos terapias a la vez). */
    @Query("SELECT c FROM Cita c WHERE c.paciente.id = :pacienteId AND c.estado IN :estados " +
           "AND c.fechaHora >= :desde AND c.fechaHora < :hasta ORDER BY c.fechaHora")
    List<Cita> findActivasPacienteEntre(@Param("pacienteId") Integer pacienteId,
                                        @Param("estados") Collection<String> estados,
                                        @Param("desde") LocalDateTime desde,
                                        @Param("hasta") LocalDateTime hasta);

    long countByEstado(String estado);

    long countByFechaHoraBetweenAndEstadoNot(LocalDateTime inicio, LocalDateTime fin, String estado);

    boolean existsByMedicoId(Integer medicoId);

    boolean existsByPacienteId(Integer pacienteId);
}
