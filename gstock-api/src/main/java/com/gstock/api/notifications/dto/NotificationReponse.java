package com.gstock.api.notifications.dto;

import java.time.Instant;
import java.util.UUID;

public record NotificationReponse(
        UUID id,
        String type,
        String priorite,
        String typeObjetLie,
        UUID idObjetLie,
        Instant creeLe,
        Instant luLe,
        Instant traiteeLe,
        String motifCloture) {
}
