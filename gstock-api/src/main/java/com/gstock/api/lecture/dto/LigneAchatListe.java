package com.gstock.api.lecture.dto;

import java.math.BigDecimal;
import java.util.UUID;

/** Ligne d'un achat, nécessaire pour construire une réception sans inventer d'identifiant. */
public record LigneAchatListe(
        UUID id, UUID produitId, BigDecimal quantiteCommandee, BigDecimal quantiteRecue,
        BigDecimal prixUnitaire) {
}
