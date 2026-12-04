package com.gstock.api.referentiels.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;

/** Corps de POST /api/v1/suppliers : l'identifiant UUID v7 vient du client (RG-GEN-013). */
public record FournisseurRequete(
        @NotNull UUID id,
        @NotBlank @Size(max = 60) String code,
        @NotBlank @Size(max = 200) String nom,
        @Size(max = 30) String telephone) {
}
