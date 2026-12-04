package com.gstock.api.lecture.dto;

import java.util.UUID;

/** Catégorie produit disponible pour la création d'un produit. */
public record CategorieListe(UUID id, String nom) {
}
