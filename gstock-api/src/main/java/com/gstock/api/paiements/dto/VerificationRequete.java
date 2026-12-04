package com.gstock.api.paiements.dto;

import jakarta.validation.constraints.NotNull;
import java.util.UUID;

/** RG-PAI-014 : vérification par un second utilisateur, différent de l'auteur de la saisie. */
public record VerificationRequete(@NotNull UUID verificateurId) {
}
