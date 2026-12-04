package com.gstock.api.administration.securite;

import java.security.Principal;
import java.util.Set;
import java.util.UUID;

/** Identite authentifiee, derivee de la base a chaque requete (jamais mise en cache dans un jeton). */
public record UtilisateurConnecte(
        UUID id,
        String identifiant,
        String nomComplet,
        Set<String> roles,
        Set<String> permissions,
        Set<UUID> depots,
        Set<UUID> caisses) implements Principal {

    @Override
    public String getName() {
        return identifiant;
    }
}
