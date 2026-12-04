package com.gstock.api.administration.dto;

import java.util.List;
import java.util.UUID;

/** Rôle et permissions effectives définies côté serveur. */
public record RoleReponse(UUID id, String nom, boolean predefini, List<String> permissions) {
}
