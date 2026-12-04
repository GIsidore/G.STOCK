package com.gstock.api.commun.audit;

import com.gstock.api.administration.securite.UtilisateurConnecte;
import com.gstock.api.commun.erreur.CodeErreur;
import com.gstock.api.commun.erreur.ExceptionMetier;
import com.gstock.api.commun.erreur.FiltreCorrelationId;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * RG-SEC-008 : journal d'audit distinct, ecriture seule, avec ancienne et nouvelle valeur,
 * auteur, date, motif et identifiant de correlation. La table est protegee par un trigger.
 */
@Service
public class JournalAuditService {

    private final JdbcTemplate jdbc;

    public JournalAuditService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional
    public void enregistrer(String action, String typeObjet, UUID idObjet,
                            String valeurAvant, String valeurApres, String motif) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (!(authentication.getPrincipal() instanceof UtilisateurConnecte utilisateur)) {
            throw ExceptionMetier.de(CodeErreur.PERMISSION_REFUSEE);
        }
        jdbc.update("""
                INSERT INTO journal_audit
                    (id, action, type_objet, id_objet, valeur_avant, valeur_apres, motif, acteur_id, correlation_id)
                VALUES (uuidv7(), ?, ?, ?, ?, ?, ?, ?, ?)
                """, action, typeObjet, idObjet, valeurAvant, valeurApres, motif,
                utilisateur.id(), FiltreCorrelationId.courant());
    }
}
