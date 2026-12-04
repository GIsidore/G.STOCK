package com.gstock.api.administration.dto;

import java.util.UUID;

/** Ligne du journal d'audit métier : acteur lisible, motif, avant/après et date. */
public record AuditReponse(
        UUID id,
        String action,
        String typeObjet,
        UUID idObjet,
        String valeurAvant,
        String valeurApres,
        String motif,
        String date,
        String acteur) {
}
