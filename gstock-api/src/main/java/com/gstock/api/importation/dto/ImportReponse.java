package com.gstock.api.importation.dto;

import java.util.UUID;

public record ImportReponse(
        UUID id,
        String typeDonnees,
        String statut,
        int valides,
        int erreurs,
        int conflits) {
}
