package com.gstock.api.caisse.dto;

import java.math.BigDecimal;
import java.util.UUID;

public record ClotureCaisseReponse(
        UUID sessionId,
        String statut,
        BigDecimal ecart,
        String sauvegardeDeclenchee) {
}
