package com.gstock.api.tableaudebord.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * Chiffres calculés côté serveur. Un champ absent signifie que l'utilisateur connecté n'a pas la
 * permission de le consulter : le navigateur n'affiche alors aucune estimation.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ResumeTableauDeBord(
        Integer ventesAujourdhui,
        Integer ventesMois,
        String chiffreAffairesMois,
        String valeurStock,
        String creancesRestantes,
        Integer paiementsAVerifier,
        Integer livraisonsEnAttente,
        Integer alertesStock) {
}
