package com.gstock.api.lecture.dto;

import java.math.BigDecimal;
import java.util.UUID;

/** Lecture seule des achats : aucun effet sur le stock. */
public record AchatListe(
        UUID id, String numero, String statut, BigDecimal total, String nomFournisseur) {
}
