package com.gstock.api.remboursements;

import com.gstock.api.administration.parametrage.ServiceParametre;
import com.gstock.api.administration.securite.UtilisateurConnecte;
import com.gstock.api.commun.IdentiteCourante;
import com.gstock.api.commun.audit.JournalAuditService;
import com.gstock.api.commun.erreur.CodeErreur;
import com.gstock.api.commun.erreur.ExceptionMetier;
import com.gstock.api.commun.validation.Decimales;
import com.gstock.api.commun.validation.Documents;
import com.gstock.api.remboursements.dto.RemboursementRequete;
import com.gstock.api.remboursements.dto.RemboursementReponse;
import java.math.BigDecimal;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** RG-PAI-011 et RG-RET-009 : un remboursement est distinct, réalisé et adossé à un crédit client. */
@Service
public class ServiceRemboursement {

    private record Credit(UUID id, UUID clientId, BigDecimal restant) {
    }

    private final JdbcTemplate jdbc;
    private final ServiceParametre parametres;
    private final JournalAuditService audit;

    public ServiceRemboursement(JdbcTemplate jdbc, ServiceParametre parametres, JournalAuditService audit) {
        this.jdbc = jdbc;
        this.parametres = parametres;
        this.audit = audit;
    }

    @Transactional
    public RemboursementReponse enregistrer(RemboursementRequete requete) {
        Documents.exigerUuidV7(requete.id(), "id");
        if (Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT EXISTS(SELECT 1 FROM remboursement_client WHERE id = ?)",
                Boolean.class, requete.id()))) {
            throw ExceptionMetier.de(CodeErreur.CONFLIT_DONNEES);
        }
        UtilisateurConnecte auteur = IdentiteCourante.obtenir();
        BigDecimal montant = Decimales.lire(requete.montant(), "montant", 2, true);
        Credit credit = verrouillerCredit(requete);
        if (credit.restant().compareTo(montant) < 0) {
            throw ExceptionMetier.de(CodeErreur.CREDIT_CLIENT_INSUFFISANT);
        }
        boolean especes = jdbc.query("""
                SELECT especes FROM mode_paiement WHERE code = ? AND actif
                """, rs -> {
                    if (!rs.next()) {
                        throw Decimales.invalide("modePaiementCode", "Ce mode de paiement n'est pas actif.");
                    }
                    return rs.getBoolean(1);
                }, requete.modePaiementCode().trim());

        UUID session = null;
        if (especes) {
            if (requete.sessionCaisseId() != null) {
                session = jdbc.query("""
                        SELECT id FROM session_caisse WHERE id = ? AND statut = 'OUVERTE' FOR UPDATE
                        """, rs -> {
                            if (!rs.next()) {
                                throw ExceptionMetier.de(CodeErreur.SESSION_CAISSE_FERMEE);
                            }
                            return UUID.fromString(rs.getString("id"));
                        }, requete.sessionCaisseId());
            } else {
                session = jdbc.queryForList("""
                        SELECT id FROM session_caisse WHERE statut = 'OUVERTE' FOR UPDATE
                        """, UUID.class).stream().findFirst()
                        .orElseThrow(() -> ExceptionMetier.de(CodeErreur.SESSION_CAISSE_FERMEE));
            }
        }
        BigDecimal seuil = BigDecimal.valueOf(parametres.lireEntier("SEUIL_REMBOURSEMENT_AUTORISATION", 0));
        if (seuil.signum() > 0 && montant.compareTo(seuil) > 0) {
            tracerAutorisation(requete, auteur);
        }

        jdbc.update("""
                INSERT INTO remboursement_client (id, client_id, credit_id, montant, statut,
                                                  realise_le, auteur_id)
                VALUES (?, ?, ?, ?, 'REALISE', NOW(), ?)
                """, requete.id(), credit.clientId(), credit.id(), montant, auteur.id());
        jdbc.update("UPDATE credit_client SET montant_restant = montant_restant - ? WHERE id = ?",
                montant, credit.id());
        if (session != null) {
            jdbc.update("""
                    INSERT INTO operation_caisse (id, session_caisse_id, type, montant, motif,
                                                  remboursement_client_id)
                    VALUES (uuidv7(), ?, 'REMBOURSEMENT', ?, ?, ?)
                    """, session, montant, requete.motif(), requete.id());
        }

        audit.enregistrer("REMBOURSEMENT_REALISE", "REMBOURSEMENT_CLIENT", requete.id(), "DEMANDE",
                "REALISE", requete.motif());
        return new RemboursementReponse(requete.id(), credit.clientId(), credit.id(),
                montant.toPlainString(), "REALISE");
    }

    private Credit verrouillerCredit(RemboursementRequete requete) {
        if (requete.creditId() == null) {
            return jdbc.query("""
                    SELECT id, client_id, montant_restant FROM credit_client
                    WHERE client_id = ? AND montant_restant > 0 ORDER BY cree_le LIMIT 1 FOR UPDATE
                    """, rs -> {
                        if (!rs.next()) {
                            throw ExceptionMetier.de(CodeErreur.CREDIT_CLIENT_INSUFFISANT);
                        }
                        return new Credit(UUID.fromString(rs.getString("id")),
                                UUID.fromString(rs.getString("client_id")), rs.getBigDecimal("montant_restant"));
                    }, requete.clientId());
        }
        return jdbc.query("""
                SELECT id, client_id, montant_restant FROM credit_client WHERE id = ? FOR UPDATE
                """, rs -> {
                    if (!rs.next()) {
                        throw ExceptionMetier.de(CodeErreur.CREDIT_CLIENT_INSUFFISANT);
                    }
                    return new Credit(UUID.fromString(rs.getString("id")),
                            UUID.fromString(rs.getString("client_id")), rs.getBigDecimal("montant_restant"));
                }, requete.creditId());
    }

    private void tracerAutorisation(RemboursementRequete requete, UtilisateurConnecte auteur) {
        if (requete.approbateurId() == null || requete.approbateurId().equals(auteur.id())
                || requete.motifAutorisation() == null || requete.motifAutorisation().isBlank()) {
            throw ExceptionMetier.de(CodeErreur.AUTORISATION_REQUISE);
        }
        Boolean habilite = jdbc.queryForObject("""
                SELECT EXISTS(
                    SELECT 1 FROM utilisateur_role ur
                    JOIN role_permission rp ON rp.role_id = ur.role_id
                    WHERE ur.utilisateur_id = ? AND rp.permission_code = 'REMBOURSEMENT_REALISER'
                )
                """, Boolean.class, requete.approbateurId());
        if (!Boolean.TRUE.equals(habilite)) {
            throw ExceptionMetier.de(CodeErreur.AUTORISATION_INVALIDE);
        }
        jdbc.update("""
                INSERT INTO autorisation_sur_place (id, type_action, type_objet, id_objet,
                                                    valeurs_operation, motif, demandeur_id,
                                                    approbateur_id, permission_requise, auto_autorisation)
                VALUES (uuidv7(), 'REMBOURSEMENT_REALISER', 'REMBOURSEMENT_CLIENT', ?, ?, ?, ?, ?,
                        'REMBOURSEMENT_REALISER', FALSE)
                """, requete.id(), requete.montant(), requete.motifAutorisation(),
                auteur.id(), requete.approbateurId());
    }
}
