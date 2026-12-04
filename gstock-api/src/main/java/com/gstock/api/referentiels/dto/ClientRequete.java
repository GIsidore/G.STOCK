package com.gstock.api.referentiels.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;

/**
 * Corps de POST /api/v1/clients. Le plafond reste facultatif : aucun montant n'est inventé pour
 * un nouveau client. Le délai est l'un des paliers du modèle (7, 15 ou 30 jours).
 */
public record ClientRequete(
        @NotNull UUID id,
        @NotBlank @Size(max = 60) String code,
        @NotBlank @Size(max = 200) String nom,
        @Size(max = 30) String telephone,
        String plafondCredit,
        Integer delaiPaiementJours,
        @NotNull UUID categorieCommercialeId) {
}
