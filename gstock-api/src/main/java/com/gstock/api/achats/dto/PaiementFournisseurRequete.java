package com.gstock.api.achats.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

/** Reglement d'un achat : operation financiere seule, sans effet sur le stock (RG-ACH-002). */
public record PaiementFournisseurRequete(
        @NotNull UUID id,
        @NotBlank String modePaiementCode,
        @NotBlank String montant,
        String reference) {
}
