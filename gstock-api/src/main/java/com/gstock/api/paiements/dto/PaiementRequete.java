package com.gstock.api.paiements.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

/**
 * RG-PAI-001 à RG-PAI-014 : encaissement réel, affecté à une vente ou un solde d'ouverture.
 * L'excédent, s'il existe, devient une avance client et jamais du chiffre d'affaires.
 */
public record PaiementRequete(
        @NotNull UUID id,
        UUID clientId,
        @NotBlank String modePaiementCode,
        @NotBlank String montantRecu,
        UUID venteId,
        UUID soldeInitialId,
        String operateur,
        String reference,
        String numeroPayeur,
        String dateOperation,
        UUID saisiPar) {
}
