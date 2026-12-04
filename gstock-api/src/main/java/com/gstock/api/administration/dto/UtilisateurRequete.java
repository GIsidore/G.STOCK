package com.gstock.api.administration.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;

/** Corps de POST /api/v1/admin/users : l'identifiant UUID v7 est fourni par le client. */
public record UtilisateurRequete(
        @NotNull UUID id,
        @NotBlank @Size(max = 100) String identifiant,
        @NotBlank @Size(max = 150) String nomComplet,
        @NotBlank @Size(max = 200) String motDePasse,
        @NotEmpty List<UUID> roles,
        List<UUID> depots,
        List<UUID> caisses) {
}
