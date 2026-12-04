package com.gstock.api.commun.autorisation;

import jakarta.validation.constraints.NotBlank;

/**
 * RG-SEC-006 : identifiants de l'approbateur saisis sur le poste du demandeur, dans la requête.
 * Le bloc n'a ni statut ni expiration : sa valeur est liée à l'opération qui le porte (RG-SEC-013).
 */
public record BlocAutorisation(
        @NotBlank String identifiant,
        @NotBlank String motDePasse,
        @NotBlank String motif) {
}
