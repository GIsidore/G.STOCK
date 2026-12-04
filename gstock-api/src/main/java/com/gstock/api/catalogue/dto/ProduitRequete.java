package com.gstock.api.catalogue.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;

/** Corps de POST /api/v1/products : l'identifiant est fourni par le client (RG-GEN-013). */
public record ProduitRequete(
        @NotNull UUID id,
        @NotBlank @Size(max = 60) String code,
        @NotBlank @Size(max = 200) String nom,
        @NotBlank String type,
        @NotBlank String prixStandard,
        @NotNull UUID categorieId,
        @NotNull UUID uniteId) {
}
