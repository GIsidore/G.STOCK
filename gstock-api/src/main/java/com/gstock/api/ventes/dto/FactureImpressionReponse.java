package com.gstock.api.ventes.dto;

/**
 * Contenu imprime d'une facture. Le contenu figé est lu dans la vente et ses lignes ; la situation
 * financiere n'en fait pas partie (RG-FAC-002 et RG-FAC-005).
 */
public record FactureImpressionReponse(
        String numero,
        String type,
        String nomClient,
        String total,
        boolean duplicata,
        String mention) {
}
