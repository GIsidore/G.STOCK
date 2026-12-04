package com.gstock.api.lecture.dto;

import java.util.UUID;

/** Catégorie commerciale disponible pour la création d'un client. */
public record CategorieCommercialeListe(UUID id, String nom) {
}
