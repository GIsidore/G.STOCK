package com.gstock.api.caisse.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.util.UUID;

/** RG-CAI-001 et RG-EXP-001 : clôture d'une session, déclenche une sauvegarde automatique. */
public record ClotureCaisseRequete(
        @NotNull UUID sessionId,
        @NotNull BigDecimal montantCompte,
        @NotBlank String motifEcart) {
}
