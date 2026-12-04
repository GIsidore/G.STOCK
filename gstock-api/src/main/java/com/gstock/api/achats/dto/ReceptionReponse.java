package com.gstock.api.achats.dto;

import java.util.UUID;

/** Etat d'une reception apres creation ou validation. */
public record ReceptionReponse(UUID id, UUID achatId, String statut, String coutTotal) {
}
