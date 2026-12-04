package com.gstock.api.stock.dto;

import jakarta.validation.constraints.NotBlank;

/** RG-STK-014 : quantité désaffectée et cause déclarée avant tout ajustement négatif. */
public record DesaffectationRequete(@NotBlank String quantite, @NotBlank String motif) {
}
