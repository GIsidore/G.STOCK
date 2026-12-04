package com.gstock.api.stock.dto;

import java.util.UUID;

/** Reponse apres enregistrement d'un mouvement ; les decimaux sont transmis en chaines. */
public record MouvementStockReponse(
        UUID id,
        UUID stockDepotId,
        String type,
        String deltaPhysique,
        String deltaValeur,
        String cumpApres) {
}
