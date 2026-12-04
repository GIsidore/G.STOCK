package com.gstock.api.achats;

import com.gstock.api.achats.dto.RetourFournisseurRequete;
import com.gstock.api.achats.dto.RetourFournisseurReponse;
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
import com.gstock.api.stock.ServiceStock.EtatStock;
import com.gstock.api.stock.dto.MouvementStockReponse;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * RG-ACH-006 et RG-ACH-008 : le retour est valide dans la transaction, sort au CUMP courant et
 * emet un avoir au prix d'achat. L'ecart de valorisation est journalise ; l'avoir et un eventuel
 * remboursement restent des operations distinctes.
 */
@Service
public class ServiceRetourFournisseur {

    private record LigneSource(UUID ligneReceptionId, UUID receptionId, UUID depotId,
                               UUID produitId, BigDecimal quantiteBase, BigDecimal prixAchat) {
    }

    private record LignePreparee(UUID ligneReceptionId, UUID depotId, UUID produitId,
                                 BigDecimal quantite, BigDecimal prixAchat) {
    }

    private final JdbcTemplate jdbc;
    private final ServiceStock stock;
    private final ServiceNumerotation numerotation;
    private final JournalAuditService audit;
    private final EvenementOutboxService outbox;

    public ServiceRetourFournisseur(JdbcTemplate jdbc, ServiceStock stock,
                                    ServiceNumerotation numerotation, JournalAuditService audit,
                                    EvenementOutboxService outbox) {
        this.jdbc = jdbc;
        this.stock = stock;
        this.numerotation = numerotation;
        this.audit = audit;
        this.outbox = outbox;
    }

    @Transactional
    public RetourFournisseurReponse enregistrer(RetourFournisseurRequete requete) {
        Documents.exigerUuidV7(requete.id(), "id");
        UtilisateurConnecte auteur = IdentiteCourante.obtenir();
        if (Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT EXISTS(SELECT 1 FROM retour_fournisseur WHERE id = ?)", Boolean.class, requete.id()))) {
            throw Decimales.invalide("id", "Ce retour existe deja.");
        }

        List<LignePreparee> lignes = new ArrayList<>();
        Set<UUID> lignesVues = new HashSet<>();
        UUID receptionId = null;
        BigDecimal montantAvoir = BigDecimal.ZERO;
        for (RetourFournisseurRequete.Ligne ligne : requete.lignes()) {
            if (!lignesVues.add(ligne.ligneReceptionId())) {
                throw Decimales.invalide("lignes", "Une ligne de reception ne peut pas etre retournee deux fois.");
            }
            BigDecimal quantite = Decimales.lire(ligne.quantite(), "quantite", 3, true);
            LigneSource source = verrouillerLigne(ligne.ligneReceptionId());
            if (receptionId == null) {
                receptionId = source.receptionId();
            } else if (!receptionId.equals(source.receptionId())) {
                throw Decimales.invalide("lignes", "Toutes les lignes d'un retour appartiennent a la meme reception.");
            }
            BigDecimal dejaRetourne = jdbc.queryForObject("""
                    SELECT COALESCE(SUM(quantite), 0) FROM ligne_retour_fournisseur
                    WHERE ligne_reception_id = ?
                    """, BigDecimal.class, ligne.ligneReceptionId());
            BigDecimal restant = Decimales.quantite(source.quantiteBase().subtract(dejaRetourne));
            if (quantite.compareTo(restant) > 0) {
                throw Decimales.invalide("quantite",
                        "La quantite retournee depasse le recu restant (" + restant + ").");
            }
            lignes.add(new LignePreparee(source.ligneReceptionId(), source.depotId(), source.produitId(),
                    Decimales.quantite(quantite), source.prixAchat()));
            montantAvoir = Decimales.montant(montantAvoir.add(
                    Decimales.montant(quantite.multiply(source.prixAchat()))));
        }
        if (montantAvoir.signum() == 0) {
            throw Decimales.invalide("lignes", "Un retour de valeur nulle ne peut pas emettre d'avoir.");
        }

        String numero = numeroRetourLibre();
        Instant maintenant = Instant.now();
        jdbc.update("""
                INSERT INTO retour_fournisseur (id, numero, reception_id, statut, date, valide_le, cree_par)
                VALUES (?, ?, ?, 'VALIDE', NOW(), NOW(), ?)
                """, requete.id(), numero, receptionId, auteur.id());

        BigDecimal ecart = BigDecimal.ZERO;
        for (LignePreparee ligne : lignes) {
            UUID ligneRetourId = jdbc.queryForObject("SELECT uuidv7()", UUID.class);
            jdbc.update("""
                    INSERT INTO ligne_retour_fournisseur (id, retour_fournisseur_id, ligne_reception_id, quantite)
                    VALUES (?, ?, ?, ?)
                    """, ligneRetourId, requete.id(), ligne.ligneReceptionId(), ligne.quantite());

            EtatStock etat = stock.verrouiller(ligne.produitId(), ligne.depotId());
            MouvementStockReponse mouvement = stock.appliquerSortie(etat, "SORTIE_RETOUR_FOURNISSEUR",
                    ligne.quantite(), "RETOUR_FOURNISSEUR", requete.id(), "Retour fournisseur",
                    auteur.id(), maintenant);
            jdbc.update("UPDATE ligne_retour_fournisseur SET mouvement_id = ? WHERE id = ?",
                    mouvement.id(), ligneRetourId);
            ecart = Decimales.montant(ecart.add(Decimales.montant(
                    ligne.quantite().multiply(etat.cump().subtract(ligne.prixAchat())))));
        }

        jdbc.update("""
                INSERT INTO avoir_fournisseur (id, retour_fournisseur_id, montant)
                VALUES (uuidv7(), ?, ?)
                """, requete.id(), montantAvoir);
        audit.enregistrer("RETOUR_FOURNISSEUR_VALIDE", "RETOUR_FOURNISSEUR", requete.id(), "", "VALIDE",
                "Sortie au CUMP, avoir au prix d'achat et ecart journalise");
        outbox.enregistrer("RETOUR_FOURNISSEUR_VALIDE", "{\"retourId\":\"" + requete.id()
                + "\",\"numero\":\"" + numero + "\",\"montantAvoir\":\"" + montantAvoir.toPlainString()
                + "\",\"ecart\":\"" + ecart.toPlainString() + "\"}");
        return new RetourFournisseurReponse(requete.id(), numero, "VALIDE", montantAvoir.toPlainString());
    }

    /** Un numero deja porte par un document n'est jamais reattribue, meme si le compteur a ete remis a zero. */
    private String numeroRetourLibre() {
        for (int tentative = 0; tentative < 20; tentative++) {
            String numero = numerotation.suivant("RTF");
            if (!Boolean.TRUE.equals(jdbc.queryForObject(
                    "SELECT EXISTS(SELECT 1 FROM retour_fournisseur WHERE numero = ?)",
                    Boolean.class, numero))) {
                return numero;
            }
        }
        throw ExceptionMetier.de(CodeErreur.CONFLIT_DONNEES);
    }

    private LigneSource verrouillerLigne(UUID ligneReceptionId) {
        LigneSource source = jdbc.query("""
                SELECT lr.id, r.id AS reception_id, r.depot_id, la.produit_id,
                       lr.quantite_base, la.prix_unitaire
                FROM ligne_reception lr
                JOIN reception r ON r.id = lr.reception_id
                JOIN ligne_achat la ON la.id = lr.ligne_achat_id
                WHERE lr.id = ? FOR UPDATE OF lr
                """, rs -> {
                    if (!rs.next()) {
                        return null;
                    }
                    return new LigneSource(UUID.fromString(rs.getString("id")),
                            UUID.fromString(rs.getString("reception_id")),
                            UUID.fromString(rs.getString("depot_id")),
                            UUID.fromString(rs.getString("produit_id")),
                            rs.getBigDecimal("quantite_base"), rs.getBigDecimal("prix_unitaire"));
                }, ligneReceptionId);
        if (source == null) {
            throw Decimales.invalide("ligneReceptionId", "Cette ligne de reception n'existe pas.");
        }
        return source;
    }
}
