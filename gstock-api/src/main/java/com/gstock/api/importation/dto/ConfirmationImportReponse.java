package com.gstock.api.importation.dto;

import java.util.UUID;

public record ConfirmationImportReponse(
        UUID id,
        String statut,
        int importes,
        int ignores) {
}
