package com.gstock.api.ventes.dto;

import com.gstock.api.commun.autorisation.BlocAutorisation;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import java.util.UUID;

/** Création d'une vente en brouillon, avec remise éventuelle et bloc d'autorisation sur place. */
public record VenteCreationRequete(
        @NotNull UUID id,
        @NotNull UUID clientId,
        @NotNull String modeReglement,
        @NotEmpty List<Ligne> lignes,
        String remiseGlobale,
        BlocAutorisation autorisation) {

    public record Ligne(
            @NotNull UUID produitId,
            @NotNull UUID depotId,
            @NotNull String quantite,
            @NotNull String prixUnitaire,
            String remise) {
    }
}
