package com.gstock.api.referentiels.dto;

import java.util.UUID;

/** Réponse de création d'un client, immédiatement sélectionnable dans une vente. */
public record ClientReponse(
        UUID id,
        String code,
        String nom,
        String telephone,
        String plafondCredit,
        Integer delaiPaiementJours,
        UUID categorieCommercialeId,
        boolean actif) {
}
