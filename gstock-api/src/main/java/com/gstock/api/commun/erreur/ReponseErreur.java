package com.gstock.api.commun.erreur;

import java.util.Map;

/**
 * Forme unique des erreurs API, imposee par la specification V1.3, section 9 :
 * { code, message, correlationId, details }.
 */
public record ReponseErreur(String code, String message, String correlationId, Map<String, Object> details) {

    public ReponseErreur {
        details = Map.copyOf(details);
    }

    public static ReponseErreur de(ExceptionMetier exception, String correlationId) {
        return new ReponseErreur(
                exception.codeErreur().name(),
                exception.getMessage(),
                correlationId,
                exception.details());
    }

    public static ReponseErreur de(CodeErreur codeErreur, String message, String correlationId, Map<String, Object> details) {
        return new ReponseErreur(codeErreur.name(), message, correlationId, details);
    }
}
