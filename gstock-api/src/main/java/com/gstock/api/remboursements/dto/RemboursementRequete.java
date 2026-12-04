package com.gstock.api.remboursements.dto;

import jakarta.validation.constraints.NotNull;
import java.util.UUID;

/** RG-PAI-011 et RG-RET-009 : tout décaissement consomme un crédit client identifié. */
public record RemboursementRequete(
        @NotNull UUID id,
        @NotNull UUID clientId,
        UUID creditId,
        @NotNull String montant,
        @NotNull String modePaiementCode,
        String motif,
        UUID approbateurId,
        String motifAutorisation,
        UUID sessionCaisseId) {
}
