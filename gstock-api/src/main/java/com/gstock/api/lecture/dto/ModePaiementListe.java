package com.gstock.api.lecture.dto;

/** Lecture seule des modes de paiement ; aucune règle d'affectation n'est décidée côté interface. */
public record ModePaiementListe(
        String code, String libelle, boolean especes, boolean referenceObligatoire, boolean actif) {
}
