package com.gstock.api.commun.validation;

import com.gstock.api.commun.erreur.ChampInvalide;
import com.gstock.api.commun.erreur.CodeErreur;
import com.gstock.api.commun.erreur.ExceptionMetier;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Map;

/**
 * Lecture stricte des montants et quantites : chaines decimales, precision limitee par le modele
 * (D-05 / RG-GEN-001). Les flottants JSON ne sont jamais acceptes.
 */
public final class Decimales {

    private static final String FORMAT_DECIMAL = "[+-]?\\d+(\\.\\d+)?";

    private Decimales() {
    }

    public static BigDecimal lire(String valeur, String champ, int decimalesMax, boolean strictementPositif) {
        if (valeur == null || !valeur.trim().matches(FORMAT_DECIMAL)) {
            throw invalide(champ, "Ce champ doit etre une chaine decimale.");
        }
        BigDecimal nombre;
        try {
            nombre = new BigDecimal(valeur.trim());
        } catch (NumberFormatException e) {
            throw invalide(champ, "Ce champ doit etre une chaine decimale.");
        }
        if (nombre.stripTrailingZeros().scale() > decimalesMax) {
            throw invalide(champ, "Ce champ accepte au plus " + decimalesMax + " decimales.");
        }
        if (strictementPositif && nombre.signum() <= 0) {
            throw invalide(champ, "Ce champ doit etre strictement positif.");
        }
        if (!strictementPositif && nombre.signum() < 0) {
            throw invalide(champ, "Ce champ ne peut pas etre negatif.");
        }
        return nombre;
    }

    public static BigDecimal montant(BigDecimal valeur) {
        return valeur.setScale(2, RoundingMode.HALF_UP);
    }

    public static BigDecimal cout(BigDecimal valeur) {
        return valeur.setScale(4, RoundingMode.HALF_UP);
    }

    public static BigDecimal quantite(BigDecimal valeur) {
        return valeur.setScale(3, RoundingMode.HALF_UP);
    }

    public static ExceptionMetier invalide(String champ, String message) {
        return ExceptionMetier.avecDetails(CodeErreur.VALIDATION_ECHEC,
                Map.of("champs", List.of(new ChampInvalide(champ, message))));
    }
}
