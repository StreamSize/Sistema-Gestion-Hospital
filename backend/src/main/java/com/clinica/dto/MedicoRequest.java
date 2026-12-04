package com.clinica.dto;

import lombok.Data;

/** Registro / edición de un profesional de salud (RF05 / HU03 / CU03). */
@Data
public class MedicoRequest {
    private String nombreCompleto;
    private String email;
    /** Contraseña inicial (opcional). Si se omite se usa "Clinica2024". */
    private String password;
    /** Nombre de la especialidad (si no existe se crea). */
    private String especialidad;
    private String numeroColegio;
    private String telefono;
}
