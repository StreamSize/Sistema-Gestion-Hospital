package com.clinica.dto;

import lombok.*;

@Data @AllArgsConstructor
public class LoginResponse {
    private String token;
    private String tipo = "Bearer";
    private Integer id;
    private String email;
    private String nombre;
    private String rol;

    public LoginResponse(String token, Integer id, String email, String nombre, String rol) {
        this.token = token;
        this.id = id;
        this.email = email;
        this.nombre = nombre;
        this.rol = rol;
    }
}
