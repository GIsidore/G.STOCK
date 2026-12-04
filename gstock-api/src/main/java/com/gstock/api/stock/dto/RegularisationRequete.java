package com.gstock.api.stock.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

/**
 * RG-STK-004 : correctionpositive d'un physique sous-estime, autorisee sur place par un
 * approbateur distinct du demandeur. La sortie qui suit est dans la meme transaction serveur.
 */
public record RegularisationRequete(
        @NotNull UUID produitId,
        @NotNull UUID depotId,
        @NotBlank String quantite,
        @NotBlank String motif,
        @NotNull UUID approbateurId,
        @NotNull UUID idSource) {
}
