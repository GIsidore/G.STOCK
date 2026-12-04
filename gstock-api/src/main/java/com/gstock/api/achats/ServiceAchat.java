package com.gstock.api.achats;

import com.gstock.api.achats.dto.AchatRequete;
import com.gstock.api.achats.dto.AchatReponse;
import com.gstock.api.achats.dto.PaiementFournisseurRequete;
import com.gstock.api.achats.dto.PaiementFournisseurReponse;
import com.gstock.api.achats.dto.ReceptionRequete;
import com.gstock.api.achats.dto.ReceptionReponse;
import com.gstock.api.administration.securite.UtilisateurConnecte;
import com.gstock.api.commun.IdentiteCourante;
import com.gstock.api.commun.audit.JournalAuditService;
import com.gstock.api.commun.erreur.CodeErreur;
import com.gstock.api.commun.erreur.ExceptionMetier;
import com.gstock.api.commun.numerotation.ServiceNumerotation;
import com.gstock.api.commun.outbox.EvenementOutboxService;
import com.gstock.api.commun.validation.Decimales;
import com.gstock.api.commun.validation.Documents;
import com.gstock.api.stock.ServiceStock;
import com.gstock.api.stock.dto.MouvementStockReponse;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * RG-ACH-001 a 005 : l'achat et la reception sont deux documents distincts. Seule la validation
 * de la reception ecrit un mouvement de stock, au cout de revient calcule apres repartition des
 * frais d'approche. Un paiement fournisseur ne touche jamais au stock.
 */
@Service
public class ServiceAchat {

    private record LigneAchat(UUID id, UUID produitId, BigDecimal commandee,
                              BigDecimal recue, BigDecimal prixUnitaire) {
    }

    private record LigneReception(UUID id, UUID ligneAchatId, UUID produitId,
                                  BigDecimal quantite, BigDecimal coutMarchandise) {
    }

    private record Reception(UUID id, UUID achatId, UUID depotId, String statut) {
    }

    private final JdbcTemplate jdbc;
    private final ServiceStock stock;
    private final ServiceNumerotation numerotation;
    private final JournalAuditService audit;
    private final EvenementOutboxService outbox;

    public ServiceAchat(JdbcTemplate jdbc, ServiceStock stock, ServiceNumerotation numerotation,
                        JournalAuditService audit, EvenementOutboxService outbox) {
        this.jdbc = jdbc;
        this.stock = stock;
        this.numerotation = numerotation;
        this.audit = audit;
        this.outbox = outbox;
    }

    @Transactional
    public AchatReponse creerAchat(AchatRequete requete) {
        Documents.exigerUuidV7(requete.id(), "id");
        if (existe("SELECT EXISTS(SELECT 1 FROM achat WHERE id = ?)", requete.id())) {
            throw Decimales.invalide("id", "Cet achat existe deja.");
        }
        if (!existe("SELECT EXISTS(SELECT 1 FROM fournisseur WHERE id = ? AND actif)",
                requete.fournisseurId())) {
            throw Decimales.invalide("fournisseurId", "Ce fournisseur n'est pas actif.");
        }

        BigDecimal total = BigDecimal.ZERO;
        Set<UUID> produits = new HashSet<>();
        List<LigneAchat> lignes = new ArrayList<>();
        for (AchatRequete.Ligne ligne : requete.lignes()) {
            exigerStockableActif(ligne.produitId());
            if (!produits.add(ligne.produitId())) {
                throw Decimales.invalide("lignes", "Un produit ne peut pas apparaitre deux fois.");
            }
            BigDecimal quantite = Decimales.lire(ligne.quantiteCommandee(), "quantiteCommandee", 3, true);
            stock.exigerPrecision(ligne.produitId(), quantite);
            BigDecimal prix = Decimales.lire(ligne.prixUnitaire(), "prixUnitaire", 2, false);
            lignes.add(new LigneAchat(null, ligne.produitId(), Decimales.quantite(quantite),
                    BigDecimal.ZERO, Decimales.montant(prix)));
            total = Decimales.montant(total.add(Decimales.montant(quantite.multiply(prix))));
        }

        jdbc.update("""
                INSERT INTO achat (id, statut, date_achat, nom_fournisseur_copie, total, fournisseur_id)
                VALUES (?, 'BROUILLON', CURRENT_DATE, ?, ?, ?)
                """, requete.id(), requete.nomFournisseur().trim(), total, requete.fournisseurId());
        for (LigneAchat ligne : lignes) {
            jdbc.update("""
                    INSERT INTO ligne_achat (id, achat_id, produit_id, quantite_commandee,
                                             facteur_conversion, prix_unitaire)
                    VALUES (uuidv7(), ?, ?, ?, 1.000, ?)
                    """, requete.id(), ligne.produitId(), ligne.commandee(), ligne.prixUnitaire());
        }
        audit.enregistrer("CREATION_ACHAT", "ACHAT", requete.id(), "", "BROUILLON",
                "Creation d'un achat en brouillon");
        return new AchatReponse(requete.id(), "BROUILLON", total.toPlainString());
    }

    @Transactional
    public ReceptionReponse creerReception(UUID achatId, ReceptionRequete requete) {
        Documents.exigerUuidV7(requete.id(), "id");
        String statutAchat = jdbc.queryForList("SELECT statut FROM achat WHERE id = ?", String.class, achatId)
                .stream().findFirst()
                .orElseThrow(() -> ExceptionMetier.de(CodeErreur.RESSOURCE_INTROUVABLE));
        if (!"BROUILLON".equals(statutAchat)) {
            throw ExceptionMetier.de(CodeErreur.TRANSITION_INTERDITE);
        }
        if (existe("SELECT EXISTS(SELECT 1 FROM reception WHERE id = ?)", requete.id())) {
            throw Decimales.invalide("id", "Cette reception existe deja.");
        }
        if (!existe("SELECT EXISTS(SELECT 1 FROM depot WHERE id = ? AND actif)", requete.depotId())) {
            throw Decimales.invalide("depotId", "Ce depot n'est pas actif.");
        }

        List<LigneReception> lignes = new ArrayList<>();
        Set<UUID> lignesVues = new HashSet<>();
        for (ReceptionRequete.Ligne ligne : requete.lignes()) {
            if (!lignesVues.add(ligne.ligneAchatId())) {
                throw Decimales.invalide("lignes", "Une ligne d'achat ne peut pas etre recue deux fois.");
            }
            BigDecimal quantite = Decimales.lire(ligne.quantite(), "quantite", 3, true);
            LigneAchat ligneAchat = verrouillerLigneAchat(ligne.ligneAchatId(), achatId);
            exigerStockableActif(ligneAchat.produitId());
            stock.exigerPrecision(ligneAchat.produitId(), quantite);

            BigDecimal enBrouillon = jdbc.queryForObject("""
                    SELECT COALESCE(SUM(lr.quantite_base), 0)
                    FROM ligne_reception lr JOIN reception r ON r.id = lr.reception_id
                    WHERE lr.ligne_achat_id = ? AND r.statut = 'BROUILLON'
                    """, BigDecimal.class, ligne.ligneAchatId());
            BigDecimal restant = Decimales.quantite(ligneAchat.commandee()
                    .subtract(ligneAchat.recue()).subtract(enBrouillon));
            if (quantite.compareTo(restant) > 0) {
                throw Decimales.invalide("quantite", "La quantite depasse le restant a recevoir (" + restant + ").");
            }
            lignes.add(new LigneReception(null, ligne.ligneAchatId(), ligneAchat.produitId(),
                    Decimales.quantite(quantite),
                    Decimales.montant(quantite.multiply(ligneAchat.prixUnitaire()))));
        }

        jdbc.update("""
                INSERT INTO reception (id, achat_id, depot_id, statut) VALUES (?, ?, ?, 'BROUILLON')
                """, requete.id(), achatId, requete.depotId());
        for (LigneReception ligne : lignes) {
            BigDecimal coutUnitaire = Decimales.cout(ligne.coutMarchandise()
                    .divide(ligne.quantite(), 10, RoundingMode.HALF_UP));
            jdbc.update("""
                    INSERT INTO ligne_reception (id, reception_id, ligne_achat_id, quantite_base,
                                                 cout_marchandise, cout_revient_unitaire)
                    VALUES (uuidv7(), ?, ?, ?, ?, ?)
                    """, requete.id(), ligne.ligneAchatId(), ligne.quantite(),
                    ligne.coutMarchandise(), coutUnitaire);
        }
        enregistrerFrais(requete.id(), requete.fraisApproche());
        audit.enregistrer("CREATION_RECEPTION", "RECEPTION", requete.id(), "", "BROUILLON",
                "Creation d'une reception en brouillon");
        return new ReceptionReponse(requete.id(), achatId, "BROUILLON", null);
    }

    @Transactional
    public ReceptionReponse validerReception(UUID receptionId) {
        UtilisateurConnecte auteur = IdentiteCourante.obtenir();
        Reception reception = jdbc.query("""
                SELECT id, achat_id, depot_id, statut FROM reception WHERE id = ? FOR UPDATE
                """, rs -> {
                    if (!rs.next()) {
                        throw ExceptionMetier.de(CodeErreur.RESSOURCE_INTROUVABLE);
                    }
                    return new Reception(UUID.fromString(rs.getString("id")),
                            UUID.fromString(rs.getString("achat_id")),
                            UUID.fromString(rs.getString("depot_id")), rs.getString("statut"));
                }, receptionId);
        if (!"BROUILLON".equals(reception.statut())) {
            throw ExceptionMetier.de(CodeErreur.TRANSITION_INTERDITE);
        }

        List<LigneReception> lignes = jdbc.query("""
                SELECT lr.id, lr.ligne_achat_id, la.produit_id, lr.quantite_base, lr.cout_marchandise
                FROM ligne_reception lr JOIN ligne_achat la ON la.id = lr.ligne_achat_id
                WHERE lr.reception_id = ? ORDER BY lr.id FOR UPDATE OF lr, la
                """, (rs, rangee) -> new LigneReception(UUID.fromString(rs.getString("id")),
                UUID.fromString(rs.getString("ligne_achat_id")),
                UUID.fromString(rs.getString("produit_id")),
                rs.getBigDecimal("quantite_base"), rs.getBigDecimal("cout_marchandise")), receptionId);
        if (lignes.isEmpty()) {
            throw ExceptionMetier.de(CodeErreur.TRANSITION_INTERDITE);
        }

        Long methodesInconnues = jdbc.queryForObject("""
                SELECT COUNT(*) FROM frais_approche
                WHERE reception_id = ? AND methode_repartition <> 'VALEUR'
                """, Long.class, receptionId);
        if (methodesInconnues != null && methodesInconnues > 0) {
            throw Decimales.invalide("fraisApproche", "Seule la repartition par valeur est disponible.");
        }
        BigDecimal totalFrais = jdbc.queryForObject(
                "SELECT COALESCE(SUM(montant), 0) FROM frais_approche WHERE reception_id = ?",
                BigDecimal.class, receptionId);
        BigDecimal totalValeur = lignes.stream().map(LigneReception::coutMarchandise)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        if (totalValeur.signum() == 0 && totalFrais.signum() > 0) {
            throw Decimales.invalide("fraisApproche", "Impossible de repartir des frais sur une valeur nulle.");
        }

        BigDecimal dejaReparti = BigDecimal.ZERO;
        BigDecimal coutTotal = BigDecimal.ZERO;
        for (int rang = 0; rang < lignes.size(); rang++) {
            LigneReception ligne = lignes.get(rang);
            LigneAchat ligneAchat = verrouillerLigneAchat(ligne.ligneAchatId(), reception.achatId());
            if (ligne.quantite().compareTo(ligneAchat.commandee().subtract(ligneAchat.recue())) > 0) {
                throw Decimales.invalide("quantite", "La quantite recue depasse le restant a recevoir.");
            }

            BigDecimal part;
            if (totalFrais.signum() == 0) {
                part = BigDecimal.ZERO.setScale(2);
            } else if (rang == lignes.size() - 1) {
                part = Decimales.montant(totalFrais.subtract(dejaReparti));
            } else {
                BigDecimal proportionnelle = Decimales.montant(totalFrais.multiply(ligne.coutMarchandise())
                        .divide(totalValeur, 10, RoundingMode.HALF_UP));
                part = Decimales.montant(proportionnelle.min(totalFrais.subtract(dejaReparti)));
            }
            dejaReparti = Decimales.montant(dejaReparti.add(part));

            BigDecimal coutRevient = Decimales.cout(Decimales.montant(ligne.coutMarchandise().add(part))
                    .divide(ligne.quantite(), 10, RoundingMode.HALF_UP));
            MouvementStockReponse mouvement = stock.appliquerEntree(ligne.produitId(),
                    reception.depotId(), "ENTREE_RECEPTION", ligne.quantite(), coutRevient,
                    "RECEPTION", receptionId, "Validation de la reception", auteur.id(), java.time.Instant.now());
            jdbc.update("""
                    UPDATE ligne_reception SET frais_approche_repartis = ?, cout_revient_unitaire = ?,
                                              mouvement_id = ?
                    WHERE id = ?
                    """, part, coutRevient, mouvement.id(), ligne.id());
            jdbc.update("UPDATE ligne_achat SET quantite_recue = quantite_recue + ? WHERE id = ?",
                    ligne.quantite(), ligne.ligneAchatId());
            coutTotal = Decimales.montant(coutTotal.add(ligne.coutMarchandise()).add(part));
        }

        String numero = numeroReceptionLibre();
        jdbc.update("""
                UPDATE reception SET statut = 'VALIDEE', numero = ?, date_reception = NOW(), validee_le = NOW()
                WHERE id = ?
                """, numero, receptionId);
        audit.enregistrer("VALIDATION_RECEPTION", "RECEPTION", receptionId, "BROUILLON", "VALIDE",
                "Entree en stock au cout de revient");
        outbox.enregistrer("RECEPTION_VALIDEE", "{\"receptionId\":\"" + receptionId
                + "\",\"numero\":\"" + numero + "\"}");
        return new ReceptionReponse(receptionId, reception.achatId(), "VALIDE", coutTotal.toPlainString());
    }

    @Transactional
    public PaiementFournisseurReponse payerFournisseur(UUID achatId, PaiementFournisseurRequete requete) {
        Documents.exigerUuidV7(requete.id(), "id");
        if (existe("SELECT EXISTS(SELECT 1 FROM paiement_fournisseur WHERE id = ?)", requete.id())) {
            throw Decimales.invalide("id", "Ce paiement existe deja.");
        }
        BigDecimal total = jdbc.queryForList("SELECT total FROM achat WHERE id = ?", BigDecimal.class, achatId)
                .stream().findFirst()
                .orElseThrow(() -> ExceptionMetier.de(CodeErreur.RESSOURCE_INTROUVABLE));
        String mode = requete.modePaiementCode().trim();
        if (!Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT EXISTS(SELECT 1 FROM mode_paiement WHERE code = ? AND actif)", Boolean.class, mode))) {
            throw Decimales.invalide("modePaiementCode", "Ce mode de paiement n'est pas actif.");
        }
        if (Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT reference_obligatoire FROM mode_paiement WHERE code = ?", Boolean.class, mode))
                && (requete.reference() == null || requete.reference().isBlank())) {
            throw Decimales.invalide("reference", "Une reference est obligatoire pour ce mode.");
        }
        BigDecimal montant = Decimales.lire(requete.montant(), "montant", 2, true);
        BigDecimal dejaPaye = jdbc.queryForObject(
                "SELECT COALESCE(SUM(montant), 0) FROM paiement_fournisseur WHERE achat_id = ?",
                BigDecimal.class, achatId);
        BigDecimal restant = Decimales.montant(total.subtract(dejaPaye));
        if (montant.compareTo(restant) > 0) {
            throw Decimales.invalide("montant", "Le montant depasse le solde dû de cet achat (" + restant + ").");
        }

        jdbc.update("""
                INSERT INTO paiement_fournisseur (id, achat_id, mode_paiement_code, montant, reference)
                VALUES (?, ?, ?, ?, ?)
                """, requete.id(), achatId, mode, montant, requete.reference());
        audit.enregistrer("PAIEMENT_FOURNISSEUR", "ACHAT", achatId, "", restant.toPlainString(),
                "Reglement fournisseur sans effet sur le stock");
        outbox.enregistrer("PAIEMENT_FOURNISSEUR_ENREGISTRE", "{\"paiementId\":\"" + requete.id()
                + "\",\"achatId\":\"" + achatId + "\"}");
        return new PaiementFournisseurReponse(requete.id(), achatId, montant.toPlainString(),
                Decimales.montant(restant.subtract(montant)).toPlainString());
    }

    /** Un numero deja porte par un document n'est jamais reattribue, meme si le compteur a ete remis a zero. */
    private String numeroReceptionLibre() {
        for (int tentative = 0; tentative < 20; tentative++) {
            String numero = numerotation.suivant("REC");
            if (!existe("SELECT EXISTS(SELECT 1 FROM reception WHERE numero = ?)", numero)) {
                return numero;
            }
        }
        throw ExceptionMetier.de(CodeErreur.CONFLIT_DONNEES);
    }

    private LigneAchat verrouillerLigneAchat(UUID ligneId, UUID achatId) {
        return jdbc.query("""
                SELECT id, produit_id, quantite_commandee, quantite_recue, prix_unitaire
                FROM ligne_achat WHERE id = ? AND achat_id = ? FOR UPDATE
                """, rs -> {
                    if (!rs.next()) {
                        throw Decimales.invalide("ligneAchatId", "Cette ligne n'appartient pas a l'achat.");
                    }
                    return new LigneAchat(UUID.fromString(rs.getString("id")),
                            UUID.fromString(rs.getString("produit_id")),
                            rs.getBigDecimal("quantite_commandee"),
                            rs.getBigDecimal("quantite_recue"), rs.getBigDecimal("prix_unitaire"));
                }, ligneId, achatId);
    }

    private void enregistrerFrais(UUID receptionId, List<ReceptionRequete.Frais> frais) {
        if (frais == null) {
            return;
        }
        for (ReceptionRequete.Frais element : frais) {
            if (element.nature() == null || element.nature().isBlank()) {
                throw Decimales.invalide("fraisApproche.nature", "La nature du frais est obligatoire.");
            }
            String methode = element.methodeRepartition() == null
                    ? "VALEUR" : element.methodeRepartition().trim();
            if (!"VALEUR".equals(methode)) {
                throw Decimales.invalide("fraisApproche.methodeRepartition",
                        "Seule la repartition par valeur est disponible.");
            }
            BigDecimal montant = Decimales.lire(element.montant(), "fraisApproche.montant", 2, true);
            jdbc.update("""
                    INSERT INTO frais_approche (id, reception_id, nature, montant, methode_repartition)
                    VALUES (uuidv7(), ?, ?, ?, ?)
                    """, receptionId, element.nature().trim(), montant, methode);
        }
    }

    private void exigerStockableActif(UUID produitId) {
        if (!existe("SELECT EXISTS(SELECT 1 FROM produit WHERE id = ? AND actif)", produitId)) {
            throw Decimales.invalide("produitId", "Ce produit n'existe pas ou est desactive.");
        }
        stock.exigerStockable(produitId);
    }

    private boolean existe(String sql, Object... arguments) {
        return Boolean.TRUE.equals(jdbc.queryForObject(sql, Boolean.class, arguments));
    }
}
