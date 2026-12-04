package com.gstock.api.administration.dto;

import java.util.List;
import java.util.UUID;

/** Fiche utilisateur sans aucun secret : ni hash ni mot de passe ne sortent du serveur. */
public record UtilisateurReponse(
        UUID id,
        String identifiant,
        String nomComplet,
        boolean actif,
        List<String> roles,
        int nombreDepots,
        int nombreCaisses) {
}
