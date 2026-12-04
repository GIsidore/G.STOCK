package com.gstock.api.stock.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import java.util.UUID;

/** Creation d'un transfert en brouillon ; la validation est une operation idempotente distincte. */
public record TransfertRequete(
        @NotNull UUID id,
        @NotNull UUID depotSourceId,
        @NotNull UUID depotCibleId,
        @NotEmpty @Valid List<Ligne> lignes) {

    public record Ligne(@NotNull UUID produitId, @NotBlank String quantite) {
    }
}
