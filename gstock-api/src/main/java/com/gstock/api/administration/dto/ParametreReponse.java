package com.gstock.api.administration.dto;

import java.util.UUID;

/** Valeur courante d'un paramètre historisé ; aFixer signale une valeur à valider avec le pilote. */
public record ParametreReponse(
        UUID id,
        String cle,
        String valeur,
        String portee,
        boolean aFixer,
        int version,
        String commentaire) {
}
