package com.gstock.api.achats.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import java.util.UUID;

/** Retour fournisseur valide dans la meme operation : sortie de stock et avoir separes. */
public record RetourFournisseurRequete(
        @NotNull UUID id,
        @NotEmpty @Valid List<Ligne> lignes) {

    public record Ligne(@NotNull UUID ligneReceptionId, @NotBlank String quantite) {
    }
}
