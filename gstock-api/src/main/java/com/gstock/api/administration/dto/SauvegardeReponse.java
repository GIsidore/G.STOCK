package com.gstock.api.administration.dto;

/** Fichier de sauvegarde détecté par l'administration, sans chemin serveur exposé. */
public record SauvegardeReponse(String nom, long tailleOctets, String modifieLe) {
}
