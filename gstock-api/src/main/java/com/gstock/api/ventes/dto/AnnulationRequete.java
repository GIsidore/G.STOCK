package com.gstock.api.ventes.dto;

import jakarta.validation.constraints.NotNull;
import java.util.UUID;

/** RG-VTE-011 et 012 : annulation motivée, autorisée et tracée ; paiements conservés. */
public record AnnulationRequete(
        @NotNull String motif,
        UUID approbateurId,
        String motifAutorisation) {
}
