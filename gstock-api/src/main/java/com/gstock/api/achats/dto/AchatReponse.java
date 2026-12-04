package com.gstock.api.achats.dto;

import java.util.UUID;

/** Etat d'un achat apres creation. Les montants sont des chaines decimales. */
public record AchatReponse(UUID id, String statut, String total) {
}
