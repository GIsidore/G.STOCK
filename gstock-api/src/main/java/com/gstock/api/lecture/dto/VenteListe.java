package com.gstock.api.lecture.dto;

import java.math.BigDecimal;
import java.util.UUID;

/** Liste des ventes : aucun secret ni donnée de paiement détaillée n'est exposée. */
public record VenteListe(
        UUID id, UUID clientId, String numero, String statut, String modeReglement,
        BigDecimal total, String creeLe) {
}
