package com.gstock.api.referentiels.dto;

import java.util.UUID;

/** Réponse de création d'un fournisseur, immédiatement utilisable dans un achat. */
public record FournisseurReponse(
        UUID id, String code, String nom, String telephone, boolean actif) {
}
