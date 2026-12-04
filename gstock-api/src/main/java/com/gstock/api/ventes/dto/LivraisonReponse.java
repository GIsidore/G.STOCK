package com.gstock.api.ventes.dto;

import java.util.Map;
import java.util.UUID;

/** Confirmation de la livraison : bon numéroté et quantités sorties par ligne. */
public record LivraisonReponse(UUID id, String numero, UUID venteId, Map<String, String> quantitesLivrees) {
}
