package com.gstock.api.remboursements.dto;

import java.util.UUID;

public record RemboursementReponse(UUID id, UUID clientId, UUID creditId, String montant, String statut) {
}
