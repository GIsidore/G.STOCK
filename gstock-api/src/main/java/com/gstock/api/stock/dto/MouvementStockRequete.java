package com.gstock.api.stock.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

/**
 * Corps de POST /api/v1/stock-movements. Toute variation de stock est liee a une source et
 * ecrite comme mouvement ; la projection est mise a jour dans la meme transaction (M-02).
 */
public record MouvementStockRequete(
        @NotBlank String type,
        @NotNull UUID produitId,
        @NotNull UUID depotId,
        @NotBlank String quantite,
        String coutUnitaire,
        String motif,
        @NotBlank String typeSource,
        @NotNull UUID idSource,
        String dateOperation) {
}
