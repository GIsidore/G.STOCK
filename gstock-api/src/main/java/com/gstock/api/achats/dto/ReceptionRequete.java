package com.gstock.api.achats.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import java.util.UUID;

/**
 * Creation d'une reception en brouillon. Le stock n'est modifie qu'a la validation ; les frais
 * d'approche sont conserves avec leur methode de repartition (RG-ACH-005).
 */
public record ReceptionRequete(
        @NotNull UUID id,
        @NotNull UUID depotId,
        @NotEmpty @Valid List<Ligne> lignes,
        @Valid List<Frais> fraisApproche) {

    public record Ligne(@NotNull UUID ligneAchatId, @NotBlank String quantite) {
    }

    public record Frais(
            @NotBlank String nature,
            @NotBlank String montant,
            String methodeRepartition) {
    }
}
