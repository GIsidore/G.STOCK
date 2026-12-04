package com.gstock.api.commun;

import com.gstock.api.administration.securite.UtilisateurConnecte;
import com.gstock.api.commun.erreur.CodeErreur;
import com.gstock.api.commun.erreur.ExceptionMetier;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/** Acces a l'identite authentifiee, sans jamais faire confiance a un champ du corps de requete. */
public final class IdentiteCourante {

    private IdentiteCourante() {
    }

    public static UtilisateurConnecte obtenir() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof UtilisateurConnecte utilisateur) {
            return utilisateur;
        }
        throw ExceptionMetier.de(CodeErreur.PERMISSION_REFUSEE);
    }
}
