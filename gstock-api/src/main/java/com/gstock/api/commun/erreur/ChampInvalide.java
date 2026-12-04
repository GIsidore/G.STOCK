package com.gstock.api.commun.erreur;

/** Champ invalide renvoye dans details.champs pour une erreur VALIDATION_ECHEC. */
public record ChampInvalide(String champ, String message) {
}
