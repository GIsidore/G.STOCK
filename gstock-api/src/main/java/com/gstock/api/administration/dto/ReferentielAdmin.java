package com.gstock.api.administration.dto;

import java.util.UUID;

/** Référentiel de périmètre proposé lors de la création d'un utilisateur. */
public record ReferentielAdmin(UUID id, String code, String nom, boolean actif) {
}
