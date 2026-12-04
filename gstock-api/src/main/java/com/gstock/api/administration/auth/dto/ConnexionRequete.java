package com.gstock.api.administration.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Corps de POST /api/v1/auth/login. */
public record ConnexionRequete(
        @NotBlank @Size(max = 100) String identifiant,
        @NotBlank @Size(max = 200) String motDePasse) {
}
