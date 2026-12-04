package com.gstock.api.paiements.dto;

import java.util.UUID;

/** Montants distincts d'un encaissement : reçu, imputé, rendu et avance non affectée (RG-PAI-013). */
public record PaiementReponse(
        UUID id,
        String modePaiementCode,
        String statutVerification,
        String montantRecu,
        String montantImpute,
        String montantRendu,
        String montantAvance) {
}
