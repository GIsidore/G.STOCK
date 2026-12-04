package com.gstock.api.lecture.dto;

import java.math.BigDecimal;
import java.util.UUID;

/** Ligne facturée d'une vente, lue dans le périmètre de l'utilisateur (RG-SEC-003). */
public record LigneVenteListe(
        UUID id, UUID produitId, UUID depotId, BigDecimal quantiteBase, BigDecimal net,
        BigDecimal quantiteLivree) {
}
