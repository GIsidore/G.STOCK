package com.gstock.api.lecture.dto;

import java.math.BigDecimal;
import java.util.UUID;

/** Session de caisse ouverte, lue dans le périmètre de l'utilisateur (RG-SEC-003). */
public record SessionCaisseListe(
        UUID id, UUID caisseId, BigDecimal fondInitial, String ouverteLe) {
}
