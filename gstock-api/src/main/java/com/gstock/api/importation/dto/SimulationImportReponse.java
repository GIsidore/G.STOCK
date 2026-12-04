package com.gstock.api.importation.dto;

import java.util.List;
import java.util.UUID;

/** Rapport de simulation : aucune écriture métier n'est effectuée à cette étape (RG-IMP-001). */
public record SimulationImportReponse(
        UUID id,
        String typeDonnees,
        String statut,
        int valides,
        int erreurs,
        int conflits,
        List<LigneImportReponse> lignes) {
}
