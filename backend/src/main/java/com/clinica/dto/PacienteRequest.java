package com.clinica.dto;

import java.time.LocalDate;
import lombok.Data;

@Data
public class PacienteRequest {
    private String nombreCompleto;
    private String email;
    private String documentoIdentidad;
    private LocalDate fechaNacimiento;
    private String sexo;
    private String grupoSanguineo;
    private String telefono;
    private String direccion;
    private String alergiasConocidas;
    private String historialResumen;
}
