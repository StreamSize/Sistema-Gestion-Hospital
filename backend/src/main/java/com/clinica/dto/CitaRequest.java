package com.clinica.dto;

import lombok.Data;
import java.time.LocalDateTime;

/** Datos para agendar o reprogramar una cita (RF06 / RF09). */
@Data
public class CitaRequest {
    private Integer pacienteId;
    private Integer medicoId;
    private LocalDateTime fechaHora;
    private Integer duracionMin;
    private String motivoConsulta;
}
