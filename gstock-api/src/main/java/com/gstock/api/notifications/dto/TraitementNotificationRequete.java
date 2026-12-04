package com.gstock.api.notifications.dto;

import jakarta.validation.constraints.NotBlank;

public record TraitementNotificationRequete(@NotBlank String motif) {
}
