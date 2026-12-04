package com.gstock.api.stock.dto;

/** Etat de la ligne après désaffectation : elle ne peut plus être livrée avant réapprovisionnement. */
public record DesaffectationReponse(
        String reservationId,
        String quantiteDesaffectee,
        String quantiteReserveeRestante,
        String statutLigne) {
}
