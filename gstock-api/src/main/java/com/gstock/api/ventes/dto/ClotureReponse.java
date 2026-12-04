package com.gstock.api.ventes.dto;

import java.util.UUID;

public record ClotureReponse(
        UUID id,
        UUID venteId,
        String quantiteCloturee,
        String reductionCreance,
        String avoirNumero) {
}
