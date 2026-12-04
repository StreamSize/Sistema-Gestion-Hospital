package com.clinica.repository;

import com.clinica.entity.Factura;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public interface FacturaRepository extends JpaRepository<Factura, Integer> {

    List<Factura> findAllByOrderByFechaEmisionDescIdDesc();

    List<Factura> findByPacienteIdOrderByFechaEmisionDesc(Integer pacienteId);

    List<Factura> findByEstadoNot(String estado);

    boolean existsByCitaId(Integer citaId);

    boolean existsByCitaIdAndEstadoNot(Integer citaId, String estado);

    boolean existsByPacienteId(Integer pacienteId);

    @Query("SELECT COALESCE(MAX(f.numero), 0) FROM Factura f WHERE f.serie = :serie")
    Integer ultimoNumero(@Param("serie") String serie);

    @Query("SELECT COALESCE(SUM(f.total), 0) FROM Factura f WHERE f.estado = 'Pagado' " +
           "AND f.fechaPago >= :desde AND f.fechaPago < :hasta")
    BigDecimal sumaPagadoEntre(@Param("desde") LocalDateTime desde, @Param("hasta") LocalDateTime hasta);

    @Query("SELECT COALESCE(SUM(f.total), 0) FROM Factura f WHERE f.estado = 'Pendiente'")
    BigDecimal sumaPendiente();

    long countByEstado(String estado);

    long countByFechaEmisionGreaterThanEqualAndFechaEmisionLessThanAndEstadoNot(
            LocalDateTime desde, LocalDateTime hasta, String estado);

    List<Factura> findByEstadoAndFechaPagoGreaterThanEqualAndFechaPagoLessThan(
            String estado, LocalDateTime desde, LocalDateTime hasta);
}
