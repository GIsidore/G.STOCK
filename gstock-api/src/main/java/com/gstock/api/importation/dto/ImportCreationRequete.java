package com.gstock.api.importation.dto;

import jakarta.validation.constraints.NotBlank;

/** Préparation d'un import : le contenu est conservé avec l'empreinte du fichier (RG-IMP-005). */
public record ImportCreationRequete(
        @NotBlank String typeDonnees,
        @NotBlank String nomFichier,
        @NotBlank String contenu) {
}
