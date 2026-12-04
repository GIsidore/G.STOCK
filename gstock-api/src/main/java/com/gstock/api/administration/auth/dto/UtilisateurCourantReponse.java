package com.gstock.api.administration.auth.dto;

import com.gstock.api.administration.securite.UtilisateurConnecte;
import java.util.Set;
import java.util.UUID;

/** Identite renvoyee par /auth/me et /auth/login ; les permissions sont celles de l'union des roles. */
public record UtilisateurCourantReponse(
        UUID id,
        String identifiant,
        String nomComplet,
        Set<String> roles,
        Set<String> permissions) {

    public static UtilisateurCourantReponse depuis(UtilisateurConnecte utilisateur) {
        return new UtilisateurCourantReponse(
                utilisateur.id(), utilisateur.identifiant(), utilisateur.nomComplet(),
                Set.copyOf(utilisateur.roles()), Set.copyOf(utilisateur.permissions()));
    }
}
