package com.gstock.api.lecture.dto;

import java.util.UUID;

public record DepotListe(UUID id, String code, String nom, boolean actif) {
}
