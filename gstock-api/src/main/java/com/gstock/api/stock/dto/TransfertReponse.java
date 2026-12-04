package com.gstock.api.stock.dto;

import java.util.UUID;

/** Etat d'un transfert apres creation ou validation. */
public record TransfertReponse(UUID id, String numero, String statut) {
}
