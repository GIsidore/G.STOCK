package com.gstock.api.ventes.dto;

import java.util.UUID;

/** Resultat de la validation d'une vente, avec la facture emise a cette occasion (D-32). */
public record VenteValidationReponse(
        UUID id,
        String numero,
        String statut,
        String factureNumero,
        String total) {
}
