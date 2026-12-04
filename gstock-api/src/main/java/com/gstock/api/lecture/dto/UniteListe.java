package com.gstock.api.lecture.dto;

import java.util.UUID;

/** Unité de mesure disponible pour la création d'un produit. */
public record UniteListe(UUID id, String code, String libelle, int precisionDecimales) {
}
