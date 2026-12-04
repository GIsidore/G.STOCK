package com.gstock.api.notifications;

import com.gstock.api.administration.parametrage.ServiceParametre;
import com.gstock.api.administration.securite.UtilisateurConnecte;
import com.gstock.api.commun.IdentiteCourante;
import com.gstock.api.commun.audit.JournalAuditService;
import com.gstock.api.commun.erreur.CodeErreur;
import com.gstock.api.commun.erreur.ExceptionMetier;
import com.gstock.api.commun.validation.Decimales;
import com.gstock.api.notifications.dto.NotificationReponse;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * RG-STK-006 et RG-NOT-001 à 006 : une vente validée sans paiement déclenche une alerte après N
 * jours sans expiration automatique de la réservation. Lire une alerte ne la traite pas.
 */
@Service
public class ServiceNotification {

    private static final String VENTE_SANS_PAIEMENT = "VENTE_SANS_PAIEMENT";

    private final JdbcTemplate jdbc;
    private final ServiceParametre parametres;
    private final JournalAuditService audit;

    public ServiceNotification(JdbcTemplate jdbc, ServiceParametre parametres, JournalAuditService audit) {
        this.jdbc = jdbc;
        this.parametres = parametres;
        this.audit = audit;
    }

    @Transactional
    public List<NotificationReponse> lister() {
        genererAlertesVentesSansPaiement();
        UtilisateurConnecte utilisateur = IdentiteCourante.obtenir();
        return jdbc.query("""
                SELECT id, type, priorite, type_objet_lie, id_objet_lie, cree_le, lu_le,
                       traitee_le, motif_cloture
                FROM notification
                WHERE destinataire_utilisateur_id = ?
                   OR destinataire_role_id IN (
                       SELECT role_id FROM utilisateur_role WHERE utilisateur_id = ?
                   )
                ORDER BY cree_le DESC, id
                """, (rs, rangee) -> new NotificationReponse(
                UUID.fromString(rs.getString("id")), rs.getString("type"), rs.getString("priorite"),
                rs.getString("type_objet_lie"), (UUID) rs.getObject("id_objet_lie"),
                instant(rs, "cree_le"), instant(rs, "lu_le"),
                instant(rs, "traitee_le"), rs.getString("motif_cloture")),
                utilisateur.id(), utilisateur.id());
    }

    @Transactional
    public NotificationReponse marquerLue(UUID id) {
        verifierDestinataire(id);
        jdbc.update("UPDATE notification SET lu_le = COALESCE(lu_le, NOW()) WHERE id = ?", id);
        return lire(id);
    }

    @Transactional
    public NotificationReponse traiter(UUID id, String motif) {
        verifierDestinataire(id);
        if (motif == null || motif.isBlank()) {
            throw Decimales.invalide("motif", "Le traitement d'une alerte exige un motif.");
        }
        jdbc.update("""
                UPDATE notification SET traitee_le = COALESCE(traitee_le, NOW()), motif_cloture = ?
                WHERE id = ?
                """, motif, id);
        audit.enregistrer("NOTIFICATION_TRAITEE", "NOTIFICATION", id, "", "TRAITEE", motif);
        return lire(id);
    }

    private void genererAlertesVentesSansPaiement() {
        int jours = parametres.lireEntier("ALERTE_VENTE_SANS_PAIEMENT_JOURS", 7);
        UUID roleResponsable = jdbc.query("""
                SELECT id FROM role WHERE nom = 'RESPONSABLE'
                """, rs -> rs.next() ? UUID.fromString(rs.getString(1)) : null);
        if (roleResponsable == null) {
            return;
        }
        List<UUID> ventes = jdbc.queryForList("""
                SELECT v.id FROM vente v
                WHERE v.statut = 'VALIDEE'
                  AND v.date_validation < NOW() - make_interval(days => ?)
                  AND NOT EXISTS (SELECT 1 FROM affectation_paiement ap WHERE ap.vente_id = v.id)
                  AND NOT EXISTS (SELECT 1 FROM paiement_client pc WHERE pc.vente_id = v.id)
                  AND NOT EXISTS (
                      SELECT 1 FROM notification n
                      WHERE n.type = ? AND n.id_objet_lie = v.id
                  )
                """, UUID.class, jours, VENTE_SANS_PAIEMENT);
        for (UUID vente : ventes) {
            jdbc.update("""
                    INSERT INTO notification (id, type, priorite, type_objet_lie, id_objet_lie,
                                              echeance, destinataire_role_id)
                    VALUES (uuidv7(), ?, 'HAUTE', 'VENTE', ?, NOW() + make_interval(days => ?), ?)
                    """, VENTE_SANS_PAIEMENT, vente, jours, roleResponsable);
        }
    }

    private void verifierDestinataire(UUID id) {
        UtilisateurConnecte utilisateur = IdentiteCourante.obtenir();
        boolean destinaire = Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS(
                    SELECT 1 FROM notification n
                    WHERE n.id = ? AND (
                        n.destinataire_utilisateur_id = ?
                        OR n.destinataire_role_id IN (
                            SELECT role_id FROM utilisateur_role WHERE utilisateur_id = ?
                        )
                    )
                )
                """, Boolean.class, id, utilisateur.id(), utilisateur.id()));
        if (!destinaire) {
            throw ExceptionMetier.de(CodeErreur.RESSOURCE_INTROUVABLE);
        }
    }

    private NotificationReponse lire(UUID id) {
        return jdbc.query("""
                SELECT id, type, priorite, type_objet_lie, id_objet_lie, cree_le, lu_le,
                       traitee_le, motif_cloture
                FROM notification WHERE id = ?
                """, rs -> {
                    if (!rs.next()) {
                        throw ExceptionMetier.de(CodeErreur.RESSOURCE_INTROUVABLE);
                    }
                    return new NotificationReponse(
                            UUID.fromString(rs.getString("id")), rs.getString("type"),
                            rs.getString("priorite"), rs.getString("type_objet_lie"),
                            (UUID) rs.getObject("id_objet_lie"),
                            instant(rs, "cree_le"), instant(rs, "lu_le"),
                            instant(rs, "traitee_le"), rs.getString("motif_cloture"));
                }, id);
    }

    private static Instant instant(java.sql.ResultSet rs, String colonne) throws java.sql.SQLException {
        java.sql.Timestamp valeur = rs.getTimestamp(colonne);
        return valeur == null ? null : valeur.toInstant();
    }
}
