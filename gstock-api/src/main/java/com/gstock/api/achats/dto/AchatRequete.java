package com.gstock.api.achats.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;

/** Creation d'un achat en brouillon : aucune reception, aucun paiement et aucun stock a cette etape. */
public record AchatRequete(
        @NotNull UUID id,
        @NotNull UUID fournisseurId,
        @NotBlank @Size(max = 200) String nomFournisseur,
        @NotEmpty @Valid List<Ligne> lignes) {

    public record Ligne(
            @NotNull UUID produitId,
            @NotBlank String quantiteCommandee,
            @NotBlank String prixUnitaire) {
    }
}
