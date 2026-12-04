package com.gstock.api.stock.dto;

/** Resultat d'une regularisation suivie de sa sortie, avec l'etat final du stock. */
public record RegularisationReponse(
        String correction,
        String sortie,
        String stockFinal,
        String valeurFinale) {
}
