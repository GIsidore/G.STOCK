package com.gstock.api.lecture.dto;

import java.math.BigDecimal;
import java.util.UUID;

/** Lecture seule du catalogue pour les formulaires de vente et de stock. */
public record ProduitListe(
        UUID id, String code, String nom, String type, BigDecimal prixStandard, boolean actif) {
}
