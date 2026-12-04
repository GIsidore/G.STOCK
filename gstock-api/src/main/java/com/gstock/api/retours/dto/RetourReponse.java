package com.gstock.api.retours.dto;

import java.util.UUID;

/** RG-RET-002 à 006 : valeur, réduction de créance, crédit et avoir du retour accepté. */
public record RetourReponse(
        UUID id,
        String numero,
        UUID venteId,
        String valeur,
        String reductionCreance,
        UUID creditId,
        String creditMontant,
        String avoirNumero) {
}
