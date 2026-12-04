package com.gstock.api.administration.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Toute modification de paramètre est motivée et historisée (RG-SEC-008). */
public record ParametreModification(
        @NotBlank @Size(max = 400) String valeur,
        @NotBlank @Size(max = 300) String motif) {
}
