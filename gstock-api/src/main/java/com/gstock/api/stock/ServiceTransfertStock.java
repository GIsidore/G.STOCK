package com.gstock.api.stock;

import com.gstock.api.administration.securite.UtilisateurConnecte;
import com.gstock.api.commun.IdentiteCourante;
import com.gstock.api.commun.audit.JournalAuditService;
import com.gstock.api.commun.erreur.CodeErreur;
import com.gstock.api.commun.erreur.ExceptionMetier;
import com.gstock.api.commun.numerotation.ServiceNumerotation;
import com.gstock.api.commun.outbox.EvenementOutboxService;
import com.gstock.api.commun.validation.Decimales;
import com.gstock.api.commun.validation.Documents;
import com.gstock.api.stock.ServiceStock.EtatStock;
import com.gstock.api.stock.dto.TransfertRequete;
import com.gstock.api.stock.dto.TransfertReponse;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * RG-STK-007 et RG-STK-015 : le transfert decremente la source et incremente la cible dans une
 * seule transaction, au CUMP source ; la valeur totale est conservee.
 */
@Service
public class ServiceTransfertStock {

    private final JdbcTemplate jdbc;
    private final ServiceStock stock;
    private final ServiceNumerotation numerotation;
    private final JournalAuditService audit;
    private final EvenementOutboxService outbox;

    public ServiceTransfertStock(JdbcTemplate jdbc, ServiceStock stock, ServiceNumerotation numerotation,
                                 JournalAuditService audit, EvenementOutboxService outbox) {
        this.jdbc = jdbc;
        this.stock = stock;
        this.numerotation = numerotation;
        this.audit = audit;
        this.outbox = outbox;
    }

    private record Ligne(UUID id, UUID produitId, BigDecimal quantite, BigDecimal cumpSource) {
    }

    private record Transfert(UUID id, String statut, UUID source, UUID cible) {
    }

    @Transactional
    public TransfertReponse creer(TransfertRequete requete) {
        Documents.exigerUuidV7(requete.id(), "id");
        UtilisateurConnecte auteur = IdentiteCourante.obtenir();
        if (requete.depotSourceId().equals(requete.depotCibleId())) {
            throw Decimales.invalide("depotCibleId", "Les depots source et cible doivent etre distincts.");
        }
        exigerDepotActif(requete.depotSourceId(), "depotSourceId");
        exigerDepotActif(requete.depotCibleId(), "depotCibleId");
        if (existe("SELECT EXISTS(SELECT 1 FROM transfert_stock WHERE id = ?)", requete.id())) {
            throw Decimales.invalide("id", "Ce transfert existe deja.");
        }
        jdbc.update("""
                INSERT INTO transfert_stock (id, depot_source_id, depot_cible_id, cree_par)
                VALUES (?, ?, ?, ?)
                """, requete.id(), requete.depotSourceId(), requete.depotCibleId(), auteur.id());

        Set<UUID> produits = new HashSet<>();
        for (TransfertRequete.Ligne ligne : requete.lignes()) {
            stock.exigerStockable(ligne.produitId());
            if (!produits.add(ligne.produitId())) {
                throw Decimales.invalide("lignes", "Un produit ne peut pas apparaitre deux fois.");
            }
            BigDecimal quantite = Decimales.lire(ligne.quantite(), "quantite", 3, true);
            stock.exigerPrecision(ligne.produitId(), quantite);
            BigDecimal cump = jdbc.queryForList("""
                    SELECT cump FROM stock_depot WHERE produit_id = ? AND depot_id = ?
                    """, BigDecimal.class, ligne.produitId(), requete.depotSourceId())
                    .stream().findFirst().orElse(BigDecimal.ZERO);
            jdbc.update("""
                    INSERT INTO ligne_transfert (id, transfert_id, produit_id, quantite, cump_source)
                    VALUES (uuidv7(), ?, ?, ?, ?)
                    """, requete.id(), ligne.produitId(), Decimales.quantite(quantite), Decimales.cout(cump));
        }
        return new TransfertReponse(requete.id(), null, "BROUILLON");
    }

    @Transactional
    public TransfertReponse valider(UUID transfertId) {
        UtilisateurConnecte auteur = IdentiteCourante.obtenir();
        Transfert transfert = jdbc.query("""
                SELECT id, statut, depot_source_id, depot_cible_id
                FROM transfert_stock WHERE id = ? FOR UPDATE
                """, rs -> {
                    if (!rs.next()) {
                        throw ExceptionMetier.de(CodeErreur.RESSOURCE_INTROUVABLE);
                    }
                    return new Transfert(UUID.fromString(rs.getString("id")),
                            rs.getString("statut"),
                            UUID.fromString(rs.getString("depot_source_id")),
                            UUID.fromString(rs.getString("depot_cible_id")));
                }, transfertId);
        if (!"BROUILLON".equals(transfert.statut())) {
            throw ExceptionMetier.de(CodeErreur.TRANSITION_INTERDITE);
        }

        List<Ligne> lignes = jdbc.query("""
                SELECT id, produit_id, quantite, cump_source FROM ligne_transfert
                WHERE transfert_id = ? ORDER BY produit_id
                """, (rs, rangee) -> new Ligne(UUID.fromString(rs.getString("id")),
                UUID.fromString(rs.getString("produit_id")), rs.getBigDecimal("quantite"),
                rs.getBigDecimal("cump_source")), transfertId);
        if (lignes.isEmpty()) {
            throw ExceptionMetier.de(CodeErreur.TRANSITION_INTERDITE);
        }

        Instant maintenant = Instant.now();
        for (Ligne ligne : lignes) {
            transfererLigne(ligne, transfert, auteur.id(), maintenant);
        }

        String numero = numerotation.suivant("TRANSFERT");
        int modifiees = jdbc.update("""
                UPDATE transfert_stock SET statut = 'VALIDE', numero = ?, date = NOW()
                WHERE id = ? AND statut = 'BROUILLON'
                """, numero, transfertId);
        if (modifiees != 1) {
            throw ExceptionMetier.de(CodeErreur.TRANSITION_INTERDITE);
        }
        audit.enregistrer("VALIDATION_TRANSFERT", "TRANSFERT_STOCK", transfertId,
                "BROUILLON", "VALIDE", "Transfert de stock");
        outbox.enregistrer("TRANSFERT_STOCK_VALIDE",
                "{\"transfertId\":\"" + transfertId + "\",\"numero\":\"" + numero + "\"}");
        return new TransfertReponse(transfertId, numero, "VALIDE");
    }

    private void transfererLigne(Ligne ligne, Transfert transfert, UUID auteurId, Instant maintenant) {
        EtatStock source = stock.verrouiller(ligne.produitId(), transfert.source());
        stock.verifierDisponible(source, ligne.quantite());

        // Quand la source est soldee, le residu d'arrondi est transfere avec elle (RG-STK-015).
        BigDecimal coutTransfere = source.cump();
        if (source.physique().compareTo(ligne.quantite()) == 0 && source.valeur().signum() != 0) {
            coutTransfere = Decimales.cout(source.valeur().divide(ligne.quantite(), 10, RoundingMode.HALF_UP));
        }
        stock.appliquerSortie(source, "TRANSFERT_SORTIE", ligne.quantite(), "TRANSFERT",
                transfert.id(), null, auteurId, maintenant);
        stock.obtenirOuCreerStock(ligne.produitId(), transfert.cible());
        stock.appliquerEntree(ligne.produitId(), transfert.cible(), "TRANSFERT_ENTREE",
                ligne.quantite(), coutTransfere, "TRANSFERT", transfert.id(),
                null, auteurId, maintenant);
    }

    private void exigerDepotActif(UUID depotId, String champ) {
        boolean actif = Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT EXISTS(SELECT 1 FROM depot WHERE id = ? AND actif)", Boolean.class, depotId));
        if (!actif) {
            throw Decimales.invalide(champ, "Ce depot n'existe pas ou n'est pas actif.");
        }
    }

    private boolean existe(String sql, Object... arguments) {
        return Boolean.TRUE.equals(jdbc.queryForObject(sql, Boolean.class, arguments));
    }
}
