package com.gstock.api.retours.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.Map;
import java.util.UUID;

/** RG-RET-001 et 008 : retour contrôlé, lignes d'origine et décision sur le bien revenu. */
public record RetourRequete(
        @NotNull UUID id,
        @NotNull UUID venteId,
        @NotEmpty Map<UUID, String> lignes,
        @NotNull String decision,
        String motif,
        UUID approbateurId,
        String motifAutorisation) {
}
