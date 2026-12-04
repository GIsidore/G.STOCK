package com.gstock.api.ventes;

import com.gstock.api.administration.securite.UtilisateurConnecte;
import com.gstock.api.commun.IdentiteCourante;
import com.gstock.api.commun.audit.JournalAuditService;
import com.gstock.api.commun.erreur.CodeErreur;
import com.gstock.api.commun.erreur.ExceptionMetier;
import com.gstock.api.commun.outbox.EvenementOutboxService;
import com.gstock.api.commun.validation.Decimales;
import com.gstock.api.commun.validation.Documents;
import com.gstock.api.remboursements.ServiceRemboursement;
import com.gstock.api.remboursements.dto.RemboursementRequete;
import com.gstock.api.ventes.dto.AnnulationRequete;
import com.gstock.api.ventes.dto.AnnulationReponse;
import com.gstock.api.ventes.dto.ClotureRequete;
import com.gstock.api.ventes.dto.ClotureReponse;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * RG-VTE-011, RG-VTE-012 et RG-LIV-009 : une vente validée n'est jamais supprimée. L'annulation
 * totale exige un livré net nul ; sinon le reste à livrer est clôturé par une opération distincte.
 */
@Service
public class ServiceAnnulation {

    private record Vente(UUID id, UUID clientId, String statut, BigDecimal total) {
    }

    private record Ligne(UUID id, BigDecimal vendue, BigDecimal livree, BigDecimal cloturee,
                         BigDecimal net) {
    }

    private record Reservation(UUID id, UUID stockId, BigDecimal quantite, BigDecimal consommee) {
    }

    private record Paiement(UUID id, UUID clientId, String mode, BigDecimal impute) {
    }

    private final JdbcTemplate jdbc;
    private final ServiceAvoir avoirs;
    private final ServiceRemboursement remboursements;
    private final JournalAuditService audit;
    private final EvenementOutboxService outbox;

    public ServiceAnnulation(JdbcTemplate jdbc, ServiceAvoir avoirs, ServiceRemboursement remboursements,
            JournalAuditService audit, EvenementOutboxService outbox) {
        this.jdbc = jdbc;
        this.avoirs = avoirs;
        this.remboursements = remboursements;
        this.audit = audit;
        this.outbox = outbox;
    }

    @Transactional
    public AnnulationReponse annuler(UUID venteId, AnnulationRequete requete) {
        UtilisateurConnecte auteur = IdentiteCourante.obtenir();
        Vente vente = vente(venteId);
        List<Ligne> lignes = lignes(venteId);
        BigDecimal livreNet = BigDecimal.ZERO;
        for (Ligne ligne : lignes) {
            BigDecimal retourne = jdbc.queryForObject("""
                    SELECT COALESCE(SUM(lrc.quantite), 0) FROM ligne_retour_client lrc
                    JOIN retour_client rc ON rc.id = lrc.retour_client_id
                    WHERE rc.vente_id = ? AND rc.statut = 'ACCEPTE' AND lrc.ligne_vente_id = ?
                    """, BigDecimal.class, venteId, ligne.id());
            livreNet = livreNet.add(ligne.livree().subtract(retourne));
        }
        if (livreNet.signum() > 0) {
            throw ExceptionMetier.de(CodeErreur.ANNULATION_TOTALE_INTERDITE);
        }
        UUID autorisation = tracerAutorisation(requete.approbateurId(), requete.motifAutorisation(),
                "VENTE_ANNULER", "VENTE_ANNULER", venteId, auteur);

        for (Ligne ligne : lignes) {
            libererReservations(ligne.id(), ligne.vendue().subtract(ligne.livree())
                    .subtract(ligne.cloturee()));
            jdbc.update("""
                    UPDATE ligne_vente SET statut_livraison = 'ANNULEE' WHERE id = ?
                    """, ligne.id());
        }
        jdbc.update("UPDATE vente SET statut = 'ANNULEE' WHERE id = ?", venteId);

        var avoir = avoirs.emettre(venteId, vente.total());
        UUID annulation = jdbc.queryForObject("SELECT uuidv7()", UUID.class);
        jdbc.update("""
                INSERT INTO annulation_vente (id, vente_id, motif, auteur_id, autorisation_id, avoir_id)
                VALUES (?, ?, ?, ?, ?, ?)
                """, annulation, venteId, requete.motif(), auteur.id(), autorisation, avoir.id());

        BigDecimal rembourse = rembourserPaiements(vente, requete.motif());
        audit.enregistrer("VENTE_ANNULEE", "VENTE", venteId, "VALIDEE", "ANNULEE", requete.motif());
        outbox.enregistrer("VENTE_ANNULEE",
                "{\"venteId\":\"" + venteId + "\",\"rembourse\":\"" + rembourse.toPlainString() + "\"}");
        return new AnnulationReponse(venteId, annulation, "ANNULEE", rembourse.toPlainString(),
                avoir.numero());
    }

    @Transactional
    public ClotureReponse cloturer(UUID venteId, ClotureRequete requete) {
        Documents.exigerUuidV7(requete.id(), "id");
        if (Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT EXISTS(SELECT 1 FROM cloture_reste_a_livrer WHERE id = ?)",
                Boolean.class, requete.id()))) {
            throw ExceptionMetier.de(CodeErreur.CONFLIT_DONNEES);
        }
        UtilisateurConnecte auteur = IdentiteCourante.obtenir();
        Vente vente = vente(venteId);
        UUID autorisation = tracerAutorisation(requete.approbateurId(), requete.motifAutorisation(),
                "LIVRAISON_CLOTURER_RESTE", "LIVRAISON_CLOTURER_RESTE", requete.id(), auteur);

        BigDecimal valeurTotale = BigDecimal.ZERO;
        BigDecimal quantiteTotale = BigDecimal.ZERO;
        for (Ligne ligne : lignes(venteId)) {
            BigDecimal restant = Decimales.quantite(ligne.vendue().subtract(ligne.livree())
                    .subtract(ligne.cloturee()));
            if (restant.signum() <= 0) {
                continue;
            }
            BigDecimal valeur = Decimales.montant(ligne.net().multiply(restant)
                    .divide(ligne.vendue(), 10, RoundingMode.HALF_UP));
            libererReservations(ligne.id(), restant);
            BigDecimal totalLivre = Decimales.quantite(ligne.livree().add(ligne.cloturee()).add(restant));
            jdbc.update("""
                    UPDATE ligne_vente SET quantite_cloturee = quantite_cloturee + ?,
                                           statut_livraison = ? WHERE id = ?
                    """, restant, totalLivre.compareTo(ligne.vendue()) == 0
                            ? "LIVREE" : "PARTIELLEMENT_LIVREE", ligne.id());
            valeurTotale = valeurTotale.add(valeur);
            quantiteTotale = quantiteTotale.add(restant);
        }
        if (quantiteTotale.signum() == 0) {
            throw ExceptionMetier.de(CodeErreur.TRANSITION_INTERDITE);
        }
        valeurTotale = Decimales.montant(valeurTotale);
        jdbc.update("""
                INSERT INTO cloture_reste_a_livrer (id, vente_id, motif, auteur_id, autorisation_id)
                VALUES (?, ?, ?, ?, ?)
                """, requete.id(), venteId, requete.motif(), auteur.id(), autorisation);
        BigDecimal reduction = Decimales.montant(valeurTotale.min(impaye(venteId).max(BigDecimal.ZERO)));
        if (reduction.signum() > 0) {
            jdbc.update("""
                    INSERT INTO ajustement_creance (id, vente_id, cloture_id, montant)
                    VALUES (uuidv7(), ?, ?, ?)
                    """, venteId, requete.id(), reduction);
        }
        var avoir = avoirs.emettre(venteId, valeurTotale);
        jdbc.update("UPDATE cloture_reste_a_livrer SET avoir_id = ? WHERE id = ?",
                avoir.id(), requete.id());
        audit.enregistrer("RESTE_A_LIVRER_CLOTURE", "VENTE", venteId, "", valeurTotale.toPlainString(),
                requete.motif());
        outbox.enregistrer("RESTE_A_LIVRER_CLOTURE",
                "{\"venteId\":\"" + venteId + "\",\"valeur\":\"" + valeurTotale.toPlainString() + "\"}");
        return new ClotureReponse(requete.id(), venteId, quantiteTotale.toPlainString(),
                reduction.toPlainString(), avoir.numero());
    }

    private BigDecimal rembourserPaiements(Vente vente, String motif) {
        List<Paiement> paiements = jdbc.query("""
                SELECT id, client_id, mode_paiement_code, montant_impute FROM paiement_client
                WHERE vente_id = ? AND montant_impute > 0
                """, (rs, rangee) -> new Paiement(UUID.fromString(rs.getString("id")),
                nullableUuid(rs.getString("client_id")), rs.getString("mode_paiement_code"),
                rs.getBigDecimal("montant_impute")), vente.id());
        BigDecimal total = BigDecimal.ZERO;
        for (Paiement paiement : paiements) {
            if (paiement.clientId() == null) {
                continue;
            }
            UUID credit = jdbc.queryForObject("SELECT uuidv7()", UUID.class);
            jdbc.update("""
                    INSERT INTO credit_client (id, client_id, type, montant_initial, montant_restant, paiement_id)
                    VALUES (?, ?, 'AVANCE', ?, ?, ?)
                    """, credit, paiement.clientId(), paiement.impute(), paiement.impute(), paiement.id());
            UUID remboursement = jdbc.queryForObject("SELECT uuidv7()", UUID.class);
            remboursements.enregistrer(new RemboursementRequete(remboursement, paiement.clientId(), credit,
                    paiement.impute().toPlainString(), paiement.mode(), motif, null, null,
                    sessionOuverteApresCloture(paiement.id())));
            total = total.add(paiement.impute());
        }
        return Decimales.montant(total);
    }

    private void libererReservations(UUID ligneId, BigDecimal quantiteALiberer) {
        if (quantiteALiberer.signum() <= 0) {
            return;
        }
        List<Reservation> reservations = jdbc.query("""
                SELECT id, stock_depot_id, quantite, quantite_consommee FROM reservation
                WHERE ligne_vente_id = ? AND statut = 'ACTIVE' FOR UPDATE
                """, (rs, rangee) -> new Reservation(UUID.fromString(rs.getString("id")),
                UUID.fromString(rs.getString("stock_depot_id")), rs.getBigDecimal("quantite"),
                rs.getBigDecimal("quantite_consommee")), ligneId);
        BigDecimal restant = Decimales.quantite(quantiteALiberer);
        for (Reservation reservation : reservations) {
            if (restant.signum() == 0) {
                break;
            }
            BigDecimal disponible = Decimales.quantite(
                    reservation.quantite().subtract(reservation.consommee()));
            BigDecimal aLiberer = restant.min(disponible);
            jdbc.update("""
                    UPDATE stock_depot SET quantite_reservee = quantite_reservee - ?, version = version + 1
                    WHERE id = ?
                    """, aLiberer, reservation.stockId());
            if (aLiberer.compareTo(disponible) == 0) {
                jdbc.update("UPDATE reservation SET statut = 'LIBEREE' WHERE id = ?", reservation.id());
            } else {
                jdbc.update("""
                        UPDATE reservation SET quantite_consommee = quantite_consommee + ? WHERE id = ?
                        """, aLiberer, reservation.id());
            }
            restant = Decimales.quantite(restant.subtract(aLiberer));
        }
    }

    private Vente vente(UUID venteId) {
        Vente vente = jdbc.query("""
                SELECT id, client_id, statut, total FROM vente WHERE id = ? FOR UPDATE
                """, rs -> {
                    if (!rs.next()) {
                        throw ExceptionMetier.de(CodeErreur.RESSOURCE_INTROUVABLE);
                    }
                    return new Vente(UUID.fromString(rs.getString("id")),
                            nullableUuid(rs.getString("client_id")), rs.getString("statut"),
                            rs.getBigDecimal("total"));
                }, venteId);
        if (!"VALIDEE".equals(vente.statut())) {
            throw ExceptionMetier.de(CodeErreur.TRANSITION_INTERDITE);
        }
        return vente;
    }

    private List<Ligne> lignes(UUID venteId) {
        return jdbc.query("""
                SELECT id, quantite_base, quantite_livree, quantite_cloturee, net FROM ligne_vente
                WHERE vente_id = ? ORDER BY id
                """, (rs, rangee) -> new Ligne(UUID.fromString(rs.getString("id")),
                rs.getBigDecimal("quantite_base"), rs.getBigDecimal("quantite_livree"),
                rs.getBigDecimal("quantite_cloturee"), rs.getBigDecimal("net")), venteId);
    }

    private BigDecimal impaye(UUID venteId) {
        BigDecimal total = jdbc.queryForObject("SELECT total FROM vente WHERE id = ?",
                BigDecimal.class, venteId);
        BigDecimal reductions = jdbc.queryForObject("""
                SELECT COALESCE(SUM(montant), 0) FROM ajustement_creance WHERE vente_id = ?
                """, BigDecimal.class, venteId);
        BigDecimal affectes = jdbc.queryForObject("""
                SELECT COALESCE(SUM(montant), 0) FROM affectation_paiement WHERE vente_id = ?
                """, BigDecimal.class, venteId);
        return Decimales.montant(total.subtract(reductions).subtract(affectes));
    }

    private UUID tracerAutorisation(UUID approbateur, String motifAutorisation, String typeAction,
            String permission, UUID idObjet, UtilisateurConnecte auteur) {
        if (approbateur == null || approbateur.equals(auteur.id())
                || motifAutorisation == null || motifAutorisation.isBlank()) {
            throw ExceptionMetier.de(CodeErreur.AUTORISATION_REQUISE);
        }
        Boolean habilite = jdbc.queryForObject("""
                SELECT EXISTS(
                    SELECT 1 FROM utilisateur_role ur
                    JOIN role_permission rp ON rp.role_id = ur.role_id
                    WHERE ur.utilisateur_id = ? AND rp.permission_code = ?
                )
                """, Boolean.class, approbateur, permission);
        if (!Boolean.TRUE.equals(habilite)) {
            throw ExceptionMetier.de(CodeErreur.AUTORISATION_INVALIDE);
        }
        UUID id = jdbc.queryForObject("SELECT uuidv7()", UUID.class);
        jdbc.update("""
                INSERT INTO autorisation_sur_place (id, type_action, type_objet, id_objet,
                                                    valeurs_operation, motif, demandeur_id,
                                                    approbateur_id, permission_requise, auto_autorisation)
                VALUES (?, ?, 'VENTE', ?, ?, ?, ?, ?, ?, FALSE)
                """, id, typeAction, idObjet, "{\"venteId\":\"" + idObjet + "\"}", motifAutorisation,
                auteur.id(), approbateur, permission);
        return id;
    }

    /** RG-VTE-012 : le remboursement suit la caisse d'origine dans sa première session ouverte. */
    private UUID sessionOuverteApresCloture(UUID paiementId) {
        UUID caisse = jdbc.query("""
                SELECT sc.caisse_id FROM paiement_client pc
                JOIN session_caisse sc ON sc.id = pc.session_caisse_id
                WHERE pc.id = ?
                """, rs -> rs.next() ? UUID.fromString(rs.getString("caisse_id")) : null, paiementId);
        if (caisse == null) {
            return null;
        }
        return jdbc.query("""
                SELECT id FROM session_caisse WHERE caisse_id = ? AND statut = 'OUVERTE' FOR UPDATE
                """, rs -> rs.next() ? UUID.fromString(rs.getString("id")) : null, caisse);
    }

    private UUID nullableUuid(String valeur) {
        return valeur == null ? null : UUID.fromString(valeur);
    }
}
