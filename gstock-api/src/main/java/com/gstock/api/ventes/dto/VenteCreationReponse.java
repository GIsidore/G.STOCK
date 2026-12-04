package com.gstock.api.ventes.dto;

import java.util.UUID;

public record VenteCreationReponse(
        UUID id,
        String statut,
        String total,
        String remiseTotale) {
}
