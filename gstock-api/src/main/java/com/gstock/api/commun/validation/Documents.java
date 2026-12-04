package com.gstock.api.commun.validation;

import com.gstock.api.commun.erreur.CodeErreur;
import com.gstock.api.commun.erreur.ExceptionMetier;
import java.util.UUID;

/** RG-GEN-013 : les identifiants de documents et de fiches sont fournis par le client en UUID v7. */
public final class Documents {

    private Documents() {
    }

    public static void exigerUuidV7(UUID id, String champ) {
        if (id == null || id.version() != 7) {
            throw ExceptionMetier.avecDetails(CodeErreur.VALIDATION_ECHEC,
                    java.util.Map.of("champs", java.util.List.of(
                            new com.gstock.api.commun.erreur.ChampInvalide(champ, "Un UUID v7 est attendu."))));
        }
    }
}
