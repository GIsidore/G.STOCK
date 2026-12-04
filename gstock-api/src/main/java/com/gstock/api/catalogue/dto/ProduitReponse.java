package com.gstock.api.catalogue.dto;

import java.util.UUID;

/** Reponse de creation d'un produit. Les montants sont des chaines decimales (RG-GEN-001). */
public record ProduitReponse(
        UUID id,
        String code,
        String nom,
        String type,
        String prixStandard,
        boolean actif) {
}
