package com.gstock.api.ventes.dto;

import java.util.UUID;

public record AnnulationReponse(
        UUID venteId,
        UUID annulationId,
        String statut,
        String montantRembourse,
        String avoirNumero) {
}
