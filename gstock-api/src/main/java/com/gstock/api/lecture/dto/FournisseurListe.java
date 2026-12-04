package com.gstock.api.lecture.dto;

import java.util.UUID;

/** Lecture seule des fournisseurs pour les formulaires d'achat. */
public record FournisseurListe(UUID id, String code, String nom, boolean actif) {
}
