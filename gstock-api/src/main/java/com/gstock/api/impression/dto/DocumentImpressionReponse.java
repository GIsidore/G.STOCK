package com.gstock.api.impression.dto;

import java.util.UUID;

public record DocumentImpressionReponse(
        UUID id,
        String numero,
        String type,
        boolean duplicata,
        String mention) {
}
