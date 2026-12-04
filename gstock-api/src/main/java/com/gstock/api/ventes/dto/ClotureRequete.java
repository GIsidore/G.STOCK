package com.gstock.api.ventes.dto;

import jakarta.validation.constraints.NotNull;
import java.util.UUID;

/** RG-LIV-009 : clôture du reste à livrer, opération distincte, autorisée et motivée. */
public record ClotureRequete(
        @NotNull UUID id,
        @NotNull String motif,
        UUID approbateurId,
        String motifAutorisation) {
}
