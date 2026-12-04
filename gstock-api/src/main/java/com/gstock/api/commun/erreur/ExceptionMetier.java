package com.gstock.api.commun.erreur;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Exception applicative porteuse d'un code stable et de details presentables a l'utilisateur.
 * Les details ne contiennent jamais de SQL, de pile d'appel ni de donnee sensible.
 */
public class ExceptionMetier extends RuntimeException {

    private final CodeErreur codeErreur;
    private final Map<String, Object> details;

    private ExceptionMetier(CodeErreur codeErreur, String message, Map<String, Object> details) {
        super(message);
        this.codeErreur = codeErreur;
        this.details = Map.copyOf(details);
    }

    public CodeErreur codeErreur() {
        return codeErreur;
    }

    public Map<String, Object> details() {
        return details;
    }

    public static ExceptionMetier de(CodeErreur codeErreur) {
        return new ExceptionMetier(codeErreur, codeErreur.messageModele(), Map.of());
    }

    /** Remplace les manicules {cle} du message par les valeurs fournies. */
    public static ExceptionMetier de(CodeErreur codeErreur, Map<String, ?> valeurs) {
        String message = codeErreur.messageModele();
        for (Map.Entry<String, ?> entree : valeurs.entrySet()) {
            message = message.replace("{" + entree.getKey() + "}", String.valueOf(entree.getValue()));
        }
        return new ExceptionMetier(codeErreur, message, Map.copyOf(valeurs));
    }

    /** Ajoute les details utiles a l'interface, y compris autorisationPossible pour les depassements. */
    public static ExceptionMetier avecDetails(CodeErreur codeErreur, Map<String, Object> details) {
        Map<String, Object> complets = new LinkedHashMap<>(details);
        if (codeErreur.autorisationPossible()) {
            complets.put("autorisationPossible", true);
        }
        String message = codeErreur.messageModele();
        for (Map.Entry<String, Object> entree : complets.entrySet()) {
            message = message.replace("{" + entree.getKey() + "}", String.valueOf(entree.getValue()));
        }
        return new ExceptionMetier(codeErreur, message, complets);
    }
}
