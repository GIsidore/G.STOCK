package com.gstock.api.ventes.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.Map;
import java.util.UUID;

/** RG-LIV-001 à 004 : une livraison porte les quantités livrées ligne par ligne. */
public record LivraisonRequete(
        @NotNull UUID id,
        @NotNull UUID venteId,
        @NotEmpty Map<UUID, String> lignes,
        String adresse,
        String contact,
        String livreur,
        UUID approbateurId,
        String motifAutorisation,
        String motif) {
}
