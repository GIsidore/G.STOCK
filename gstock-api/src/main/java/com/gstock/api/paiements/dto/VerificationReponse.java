package com.gstock.api.paiements.dto;

import java.util.UUID;

/** Confirmation de la vérification d'un paiement non espèces. */
public record VerificationReponse(UUID id, String statutVerification) {
}
