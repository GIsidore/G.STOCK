package com.gstock.api.achats.dto;

import java.util.UUID;

/** Paiement enregistre, avec le solde encore du apres ce reglement. */
public record PaiementFournisseurReponse(UUID id, UUID achatId, String montant, String soldeRestant) {
}
