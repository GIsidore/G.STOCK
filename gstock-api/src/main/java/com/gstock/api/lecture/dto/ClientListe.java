package com.gstock.api.lecture.dto;

import java.math.BigDecimal;
import java.util.UUID;

/** Lecture seule des clients ; aucun plafond ni donnée sensible supplémentaire. */
public record ClientListe(UUID id, String code, String nom, BigDecimal plafondCredit) {
}
