package com.gstock.api.administration.auth.dto;

/** Le jeton opaque n'est renvoye qu'ici : il n'est jamais journalise ni remis en cache cote serveur. */
public record ConnexionReponse(
        String jeton,
        String type,
        int expireDansMinutes,
        UtilisateurCourantReponse utilisateur) {
}
