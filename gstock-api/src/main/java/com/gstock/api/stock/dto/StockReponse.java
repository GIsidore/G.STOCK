package com.gstock.api.stock.dto;

import java.util.UUID;

/** Projection d'un couple produit/depot, lue sans jamais modifier le stock. */
public record StockReponse(
        UUID produitId,
        UUID depotId,
        String quantitePhysique,
        String quantiteReservee,
        String quantiteEnControle,
        String quantiteBloquee,
        String quantiteDisponible,
        String cump,
        String valeurStock,
        int version) {
}
