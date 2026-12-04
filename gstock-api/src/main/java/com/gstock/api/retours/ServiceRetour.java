package com.gstock.api.retours;

import com.gstock.api.administration.securite.UtilisateurConnecte;
import com.gstock.api.commun.IdentiteCourante;
import com.gstock.api.commun.audit.JournalAuditService;
import com.gstock.api.commun.erreur.CodeErreur;
import com.gstock.api.commun.erreur.ExceptionMetier;
import com.gstock.api.commun.numerotation.ServiceNumerotation;
import com.gstock.api.commun.outbox.EvenementOutboxService;
import com.gstock.api.commun.validation.Decimales;
import com.gstock.api.commun.validation.Documents;
import com.gstock.api.retours.dto.RetourRequete;
import com.gstock.api.retours.dto.RetourReponse;
import com.gstock.api.ventes.ServiceAvoir;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * RG-RET-001 à 010 : valeur calculée au net réellement facturé, entrée en contrôle, réduction
 * de créance immuable, crédit client, avoir et traçabilité du contrôle.
 */
@Service
public class ServiceRetour {

    private static final Set<String> DECISIONS = Set.of(
            "REMISE_EN_VENTE", "DECLASSE", "ENDOMMAGE", "PERDU");

    private record Vente(UUID id, UUID clientId, String statut, BigDecimal total) {
    }

    private record Ligne(UUID id, UUID produitId, UUID depotId, BigDecimal vendue, BigDecimal livree,
                         BigDecimal net, BigDecimal coutReference) {
    }

    private record Valeur(Ligne ligne, BigDecimal quantite, BigDecimal montant, BigDecimal cout) {
    }

    private record EtatStock(UUID id, BigDecimal physique, BigDecimal valeur, BigDecimal cump) {
    }

    private final JdbcTemplate jdbc;
    private final ServiceNumerotation numerotation;
    private final ServiceAvoir avoirs;
    private final JournalAuditService audit;
    private final EvenementOutboxService outbox;

    public ServiceRetour(JdbcTemplate jdbc, ServiceNumerotation numerotation, ServiceAvoir avoirs,
            JournalAuditService audit, EvenementOutboxService outbox) {
        this.jdbc = jdbc;
        this.numerotation = numerotation;
        this.avoirs = avoirs;
        this.audit = audit;
        this.outbox = outbox;
    }

    @Transactional
    public RetourReponse enregistrer(RetourRequete requete) {
        Documents.exigerUuidV7(requete.id(), "id");
        if (existe("SELECT EXISTS(SELECT 1 FROM retour_client WHERE id = ?)", requete.id())) {
            throw ExceptionMetier.de(CodeErreur.CONFLIT_DONNEES);
        }
        UtilisateurConnecte auteur = IdentiteCourante.obtenir();
        String decision = requete.decision() == null ? "" : requete.decision().trim();
        if (!DECISIONS.contains(decision)) {
            throw Decimales.invalide("decision", "Décision de retour inconnue.");
        }
        Vente vente = jdbc.query("""
                SELECT id, client_id, statut, total FROM vente WHERE id = ? FOR UPDATE
                """, rs -> {
                    if (!rs.next()) {
                        throw ExceptionMetier.de(CodeErreur.RESSOURCE_INTROUVABLE);
                    }
                    return new Vente(UUID.fromString(rs.getString("id")),
                            nullableUuid(rs.getString("client_id")), rs.getString("statut"),
                            rs.getBigDecimal("total"));
                }, requete.venteId());
        if (!"VALIDEE".equals(vente.statut())) {
            throw ExceptionMetier.de(CodeErreur.TRANSITION_INTERDITE);
        }
        if (requete.lignes() == null || requete.lignes().isEmpty()) {
            throw Decimales.invalide("lignes", "Un retour porte au moins une ligne.");
        }
        UUID controlePar = auteur.id();
        if (requete.approbateurId() != null) {
            tracerApprobation(requete, requete.id(), "RETOUR_VALIDER", "RETOUR_VALIDER", auteur);
            controlePar = requete.approbateurId();
        }

        List<Valeur> valeurs = new ArrayList<>();
        BigDecimal valeurTotale = BigDecimal.ZERO;
        for (var entree : requete.lignes().entrySet()) {
            BigDecimal quantite = Decimales.lire(entree.getValue(), "quantite", 3, true);
            Ligne ligne = ligne(entree.getKey(), vente.id());
            BigDecimal dejaQuantite = jdbc.queryForObject("""
                    SELECT COALESCE(SUM(lrc.quantite), 0) FROM ligne_retour_client lrc
                    JOIN retour_client rc ON rc.id = lrc.retour_client_id
                    WHERE rc.vente_id = ? AND rc.statut = 'ACCEPTE' AND lrc.ligne_vente_id = ?
                    """, BigDecimal.class, vente.id(), ligne.id());
            BigDecimal retournable = Decimales.quantite(ligne.livree().subtract(dejaQuantite));
            if (quantite.compareTo(retournable) > 0) {
                throw ExceptionMetier.de(CodeErreur.QUANTITE_RETOURNEE_NON_ADMISSIBLE);
            }
            BigDecimal dejaValeur = jdbc.queryForObject("""
                    SELECT COALESCE(SUM(lrc.montant_remboursable), 0) FROM ligne_retour_client lrc
                    JOIN retour_client rc ON rc.id = lrc.retour_client_id
                    WHERE rc.vente_id = ? AND rc.statut = 'ACCEPTE' AND lrc.ligne_vente_id = ?
                    """, BigDecimal.class, vente.id(), ligne.id());
            BigDecimal cumulee = Decimales.montant(ligne.net()
                    .multiply(dejaQuantite.add(quantite))
                    .divide(ligne.vendue(), 10, RoundingMode.HALF_UP));
            BigDecimal valeur = Decimales.montant(cumulee.subtract(dejaValeur).max(BigDecimal.ZERO));
            valeurs.add(new Valeur(ligne, Decimales.quantite(quantite), valeur, ligne.coutReference()));
            valeurTotale = valeurTotale.add(valeur);
        }
        valeurTotale = Decimales.montant(valeurTotale);
        if (valeurTotale.signum() == 0) {
            throw Decimales.invalide("lignes", "La valeur du retour est nulle.");
        }

        for (Valeur valeur : valeurs) {
            entrerEnControle(valeur, requete, auteur, decision);
        }

        String numero = numeroLibre();
        jdbc.update("""
                INSERT INTO retour_client (id, numero, vente_id, statut, motif, controle_par)
                VALUES (?, ?, ?, 'CONTROLE', ?, ?)
                """, requete.id(), numero, vente.id(), requete.motif(), controlePar);
        for (Valeur valeur : valeurs) {
            jdbc.update("""
                    INSERT INTO ligne_retour_client (id, retour_client_id, ligne_vente_id, quantite,
                                                     decision, montant_remboursable, cout_fige)
                    VALUES (uuidv7(), ?, ?, ?, ?, ?, ?)
                    """, requete.id(), valeur.ligne().id(), valeur.quantite(), decision,
                    valeur.montant(), Decimales.cout(valeur.cout()));
        }

        BigDecimal impaye = impaye(vente.id());
        BigDecimal reduction = Decimales.montant(valeurTotale.min(impaye.max(BigDecimal.ZERO)));
        if (reduction.signum() > 0) {
            jdbc.update("""
                    INSERT INTO ajustement_creance (id, vente_id, retour_client_id, montant)
                    VALUES (uuidv7(), ?, ?, ?)
                    """, vente.id(), requete.id(), reduction);
        }
        BigDecimal creditMontant = Decimales.montant(valeurTotale.subtract(reduction));
        UUID credit = null;
        if (creditMontant.signum() > 0) {
            if (vente.clientId() == null) {
                throw ExceptionMetier.de(CodeErreur.CLIENT_REQUIS);
            }
            credit = jdbc.queryForObject("SELECT uuidv7()", UUID.class);
            jdbc.update("""
                    INSERT INTO credit_client (id, client_id, type, montant_initial, montant_restant,
                                               retour_client_id)
                    VALUES (?, ?, 'AVOIR_RETOUR', ?, ?, ?)
                    """, credit, vente.clientId(), creditMontant, creditMontant, requete.id());
        }

        var avoir = avoirs.emettre(vente.id(), valeurTotale);
        jdbc.update("""
                UPDATE retour_client SET statut = 'ACCEPTE', avoir_id = ? WHERE id = ?
                """, avoir.id(), requete.id());

        audit.enregistrer("RETOUR_CLIENT_ACCEPTE", "RETOUR_CLIENT", requete.id(), "",
                valeurTotale.toPlainString(), "Retour contrôle : " + decision);
        outbox.enregistrer("RETOUR_CLIENT_ACCEPTE",
                "{\"retourId\":\"" + requete.id() + "\",\"venteId\":\"" + vente.id()
                        + "\",\"valeur\":\"" + valeurTotale.toPlainString() + "\"}");
        return new RetourReponse(requete.id(), numero, vente.id(), valeurTotale.toPlainString(),
                reduction.toPlainString(), credit,
                creditMontant.toPlainString(), avoir.numero());
    }

    private void entrerEnControle(Valeur valeur, RetourRequete requete, UtilisateurConnecte auteur,
            String decision) {
        EtatStock etat = jdbc.query("""
                SELECT id, quantite_physique, valeur_stock, cump FROM stock_depot
                WHERE produit_id = ? AND depot_id = ? FOR UPDATE
                """, rs -> {
                    if (!rs.next()) {
                        throw ExceptionMetier.de(CodeErreur.LIGNE_NON_COUVERTE);
                    }
                    return new EtatStock(UUID.fromString(rs.getString("id")),
                            rs.getBigDecimal("quantite_physique"), rs.getBigDecimal("valeur_stock"),
                            rs.getBigDecimal("cump"));
                }, valeur.ligne().produitId(), valeur.ligne().depotId());
        BigDecimal valeurEntree = Decimales.montant(valeur.cout().multiply(valeur.quantite()));
        BigDecimal physique = Decimales.quantite(etat.physique().add(valeur.quantite()));
        BigDecimal valeurStock = Decimales.montant(etat.valeur().add(valeurEntree));
        BigDecimal cump = physique.signum() == 0 ? etat.cump()
                : Decimales.cout(valeurStock.divide(physique, 10, RoundingMode.HALF_UP));
        jdbc.update("""
                UPDATE stock_depot SET quantite_physique = ?, quantite_en_controle = quantite_en_controle + ?,
                                       valeur_stock = ?, cump = ?, version = version + 1
                WHERE id = ?
                """, physique, valeur.quantite(), valeurStock, cump, etat.id());
        jdbc.update("""
                INSERT INTO mouvement_stock (id, stock_depot_id, type, delta_physique, delta_controle,
                                             delta_bloque, cout_unitaire, delta_valeur, motif,
                                             type_source, id_source, date_operation, date_validation, auteur_id)
                VALUES (uuidv7(), ?, 'ENTREE_RETOUR_CLIENT', ?, ?, 0, ?, ?, ?, 'RETOUR_CLIENT', ?,
                        NOW(), NOW(), ?)
                """, etat.id(), valeur.quantite(), valeur.quantite(),
                Decimales.cout(valeur.cout()), valeurEntree,
                "Retour " + decision + " de la vente " + valeur.ligne().id(), requete.id(), auteur.id());
    }

    private Ligne ligne(UUID ligneId, UUID venteId) {
        return jdbc.query("""
                SELECT id, produit_id, depot_id, quantite_base, quantite_livree, net, cout_reference
                FROM ligne_vente WHERE id = ? AND vente_id = ? FOR UPDATE
                """, rs -> {
                    if (!rs.next()) {
                        throw ExceptionMetier.de(CodeErreur.RESSOURCE_INTROUVABLE);
                    }
                    return new Ligne(UUID.fromString(rs.getString("id")),
                            UUID.fromString(rs.getString("produit_id")),
                            UUID.fromString(rs.getString("depot_id")),
                            rs.getBigDecimal("quantite_base"), rs.getBigDecimal("quantite_livree"),
                            rs.getBigDecimal("net"), nullableDecimal(rs.getBigDecimal("cout_reference")));
                }, ligneId, venteId);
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

    private UUID tracerApprobation(RetourRequete requete, UUID idObjet, String typeAction,
            String permission, UtilisateurConnecte auteur) {
        if (auteur.id().equals(requete.approbateurId())) {
            throw ExceptionMetier.de(CodeErreur.AUTORISATION_INVALIDE);
        }
        if (requete.motifAutorisation() == null || requete.motifAutorisation().isBlank()) {
            throw Decimales.invalide("motifAutorisation", "Une autorisation exige un motif.");
        }
        if (!habilitation(requete.approbateurId(), permission)) {
            throw ExceptionMetier.de(CodeErreur.AUTORISATION_INVALIDE);
        }
        UUID id = jdbc.queryForObject("SELECT uuidv7()", UUID.class);
        jdbc.update("""
                INSERT INTO autorisation_sur_place (id, type_action, type_objet, id_objet,
                                                    valeurs_operation, motif, demandeur_id,
                                                    approbateur_id, permission_requise, auto_autorisation)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, FALSE)
                """, id, typeAction, "RETOUR_CLIENT", idObjet,
                "{\"venteId\":\"" + requete.venteId() + "\"}", requete.motifAutorisation(),
                auteur.id(), requete.approbateurId(), permission);
        return id;
    }

    private boolean habilitation(UUID utilisateurId, String permission) {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS(
                    SELECT 1 FROM utilisateur_role ur
                    JOIN role_permission rp ON rp.role_id = ur.role_id
                    WHERE ur.utilisateur_id = ? AND rp.permission_code = ?
                )
                """, Boolean.class, utilisateurId, permission));
    }

    private String numeroLibre() {
        for (int tentative = 0; tentative < 20; tentative++) {
            String numero = numerotation.suivant("RETOUR_CLIENT");
            if (!existe("SELECT EXISTS(SELECT 1 FROM retour_client WHERE numero = ?)", numero)) {
                return numero;
            }
        }
        throw ExceptionMetier.de(CodeErreur.CONFLIT_DONNEES);
    }

    private BigDecimal nullableDecimal(BigDecimal valeur) {
        return valeur == null ? BigDecimal.ZERO.setScale(4) : valeur;
    }

    private UUID nullableUuid(String valeur) {
        return valeur == null ? null : UUID.fromString(valeur);
    }

    private boolean existe(String sql, Object... arguments) {
        return Boolean.TRUE.equals(jdbc.queryForObject(sql, Boolean.class, arguments));
    }
}
