package com.gstock.api.importation.dto;

/** Résultat d'une ligne du fichier : VALIDE, ERREUR ou CONFLIT, avec son message. */
public record LigneImportReponse(
        int numero,
        String statut,
        String message) {
}
