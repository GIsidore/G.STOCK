package com.gstock.api.stock;

import com.gstock.api.administration.securite.UtilisateurConnecte;
import com.gstock.api.commun.IdentiteCourante;
import com.gstock.api.commun.erreur.CodeErreur;
import com.gstock.api.commun.erreur.ExceptionMetier;
import com.gstock.api.commun.validation.Decimales;
import com.gstock.api.stock.dto.MouvementStockRequete;
import com.gstock.api.stock.dto.MouvementStockReponse;
import com.gstock.api.stock.dto.StockReponse;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * RG-STK-001 a 016 : StockDepot n'est qu'une projection de MouvementStock. Toute ecriture
 * verrouille la ligne, controle le disponible et ecrit le mouvement dans la meme transaction.
 */
@Service
public class ServiceStock {

    private static final Set<String> ENTREES = Set.of("ENTREE_STOCK_INITIAL", "AJUSTEMENT_POSITIF");
    private static final Set<String> SORTIES = Set.of("SORTIE_PERTE", "AJUSTEMENT_NEGATIF");

    private final JdbcTemplate jdbc;

    public ServiceStock(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Etat verrouille d'un couple produit/depot ; id vaut null quand aucun stock n'existe. */
    public record EtatStock(UUID id, UUID produitId, UUID depotId, BigDecimal physique,
                            BigDecimal reserve, BigDecimal controle, BigDecimal bloque,
                            BigDecimal valeur, BigDecimal cump, int version) {

        public BigDecimal disponible() {
            return physique.subtract(reserve).subtract(controle).subtract(bloque);
        }

        public static EtatStock vide(UUID produitId, UUID depotId) {
            return new EtatStock(null, produitId, depotId, BigDecimal.ZERO, BigDecimal.ZERO,
                    BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, 0);
        }
    }

    @Transactional(readOnly = true)
    public StockReponse lire(UUID produitId, UUID depotId) {
        EtatStock etat = lireSansVerrou(produitId, depotId);
        return new StockReponse(produitId, depotId,
                etat.physique().toPlainString(), etat.reserve().toPlainString(),
                etat.controle().toPlainString(), etat.bloque().toPlainString(),
                etat.disponible().toPlainString(), etat.cump().toPlainString(),
                etat.valeur().toPlainString(), etat.version());
    }

    @Transactional
    public MouvementStockReponse enregistrer(MouvementStockRequete requete) {
        UtilisateurConnecte auteur = IdentiteCourante.obtenir();
        String type = requete.type().trim();
        boolean entree = ENTREES.contains(type);
        if (!entree && !SORTIES.contains(type)) {
            throw Decimales.invalide("type", "Ce type de mouvement n'est pas exposé directement.");
        }
        BigDecimal quantite = Decimales.lire(requete.quantite(), "quantite", 3, true);
        exigerStockable(requete.produitId());
        exigerPrecision(requete.produitId(), quantite);
        exigerDepotActif(requete.depotId());
        if (type.startsWith("AJUSTEMENT") && (requete.motif() == null || requete.motif().isBlank())) {
            throw Decimales.invalide("motif", "Toute correction de stock exige un motif.");
        }
        Instant dateOperation = lireDate(requete.dateOperation());

        if (entree) {
            BigDecimal cout = Decimales.lire(requete.coutUnitaire(), "coutUnitaire", 4, false);
            return appliquerEntree(requete.produitId(), requete.depotId(), type, quantite, cout,
                    requete.typeSource(), requete.idSource(), requete.motif(), auteur.id(), dateOperation);
        }
        EtatStock etat = verrouiller(requete.produitId(), requete.depotId());
        return appliquerSortie(etat, type, quantite, requete.typeSource(), requete.idSource(),
                requete.motif(), auteur.id(), dateOperation);
    }

    /** Entree generique : recalcul du CUMP par moyenne ponderee (RG-STK-015). */
    public MouvementStockReponse appliquerEntree(UUID produitId, UUID depotId, String type,
            BigDecimal quantite, BigDecimal coutUnitaire, String typeSource, UUID idSource,
            String motif, UUID auteurId, Instant dateOperation) {
        UUID stockId = obtenirOuCreerStock(produitId, depotId);
        EtatStock etat = verrouillerParId(stockId);
        BigDecimal deltaValeur = Decimales.montant(quantite.multiply(coutUnitaire));
        BigDecimal nouvellePhysique = Decimales.quantite(etat.physique().add(quantite));
        BigDecimal nouvelleValeur = Decimales.montant(etat.valeur().add(deltaValeur));
        BigDecimal nouveauCump = nouvellePhysique.signum() == 0
                ? etat.cump()
                : Decimales.cout(nouvelleValeur.divide(nouvellePhysique, 10, RoundingMode.HALF_UP));
        jdbc.update("""
                UPDATE stock_depot SET quantite_physique = ?, valeur_stock = ?, cump = ?, version = version + 1
                WHERE id = ?
                """, nouvellePhysique, nouvelleValeur, nouveauCump, stockId);
        return ecrireMouvement(stockId, type, Decimales.quantite(quantite), BigDecimal.ZERO,
                BigDecimal.ZERO, Decimales.cout(coutUnitaire), deltaValeur, motif, typeSource,
                idSource, auteurId, dateOperation, nouveauCump);
    }

    /** Sortie au CUMP courant : le CUMP n'est pas modifie ; le residu est solde a quantite nulle. */
    public MouvementStockReponse appliquerSortie(EtatStock etat, String type, BigDecimal quantite,
            String typeSource, UUID idSource, String motif, UUID auteurId, Instant dateOperation) {
        verifierDisponible(etat, quantite);
        BigDecimal cout = etat.cump();
        BigDecimal deltaValeur = Decimales.montant(quantite.multiply(cout)).min(etat.valeur());
        BigDecimal nouvellePhysique = Decimales.quantite(etat.physique().subtract(quantite));
        BigDecimal nouvelleValeur = nouvellePhysique.signum() == 0
                ? BigDecimal.ZERO
                : Decimales.montant(etat.valeur().subtract(deltaValeur));
        jdbc.update("""
                UPDATE stock_depot SET quantite_physique = ?, valeur_stock = ?, version = version + 1
                WHERE id = ?
                """, nouvellePhysique, nouvelleValeur, etat.id());
        return ecrireMouvement(etat.id(), type, Decimales.quantite(quantite).negate(), BigDecimal.ZERO,
                BigDecimal.ZERO, cout, deltaValeur.negate(), motif, typeSource, idSource,
                auteurId, dateOperation, cout);
    }

    public EtatStock verrouiller(UUID produitId, UUID depotId) {
        UUID stockId = jdbc.queryForList("""
                SELECT id FROM stock_depot WHERE produit_id = ? AND depot_id = ? FOR UPDATE
                """, UUID.class, produitId, depotId).stream().findFirst().orElse(null);
        return stockId == null ? EtatStock.vide(produitId, depotId) : verrouillerParId(stockId);
    }

    public EtatStock verrouillerParId(UUID stockId) {
        return jdbc.query("""
                SELECT id, produit_id, depot_id, quantite_physique, quantite_reservee,
                       quantite_en_controle, quantite_bloquee, valeur_stock, cump, version
                FROM stock_depot WHERE id = ? FOR UPDATE
                """, rs -> {
                    if (!rs.next()) {
                        throw ExceptionMetier.de(CodeErreur.RESSOURCE_INTROUVABLE);
                    }
                    return new EtatStock(UUID.fromString(rs.getString("id")),
                            UUID.fromString(rs.getString("produit_id")),
                            UUID.fromString(rs.getString("depot_id")),
                            rs.getBigDecimal("quantite_physique"),
                            rs.getBigDecimal("quantite_reservee"),
                            rs.getBigDecimal("quantite_en_controle"),
                            rs.getBigDecimal("quantite_bloquee"),
                            rs.getBigDecimal("valeur_stock"),
                            rs.getBigDecimal("cump"),
                            rs.getInt("version"));
                }, stockId);
    }

    public void verifierDisponible(EtatStock etat, BigDecimal quantite) {
        if (etat.disponible().compareTo(quantite) < 0) {
            throw ExceptionMetier.avecDetails(CodeErreur.STOCK_INSUFFISANT,
                    Map.of("disponible", etat.disponible().toPlainString(),
                            "produitId", etat.produitId().toString(),
                            "depotId", etat.depotId().toString()));
        }
    }

    public void exigerStockable(UUID produitId) {
        String type = jdbc.queryForList("""
                SELECT type FROM produit WHERE id = ?
                """, String.class, produitId).stream().findFirst()
                .orElseThrow(() -> ExceptionMetier.de(CodeErreur.RESSOURCE_INTROUVABLE));
        if (!"STOCKABLE".equals(type)) {
            throw Decimales.invalide("produitId", "Un produit SERVICE ne peut pas porter de stock.");
        }
    }

    private EtatStock lireSansVerrou(UUID produitId, UUID depotId) {
        return jdbc.query("""
                SELECT id, produit_id, depot_id, quantite_physique, quantite_reservee,
                       quantite_en_controle, quantite_bloquee, valeur_stock, cump, version
                FROM stock_depot WHERE produit_id = ? AND depot_id = ?
                """, rs -> {
                    if (!rs.next()) {
                        return EtatStock.vide(produitId, depotId);
                    }
                    return new EtatStock(UUID.fromString(rs.getString("id")),
                            UUID.fromString(rs.getString("produit_id")),
                            UUID.fromString(rs.getString("depot_id")),
                            rs.getBigDecimal("quantite_physique"),
                            rs.getBigDecimal("quantite_reservee"),
                            rs.getBigDecimal("quantite_en_controle"),
                            rs.getBigDecimal("quantite_bloquee"),
                            rs.getBigDecimal("valeur_stock"),
                            rs.getBigDecimal("cump"),
                            rs.getInt("version"));
                }, produitId, depotId);
    }

    public UUID obtenirOuCreerStock(UUID produitId, UUID depotId) {
        jdbc.update("""
                INSERT INTO stock_depot (id, produit_id, depot_id) VALUES (uuidv7(), ?, ?)
                ON CONFLICT (produit_id, depot_id) DO NOTHING
                """, produitId, depotId);
        return jdbc.queryForList("""
                SELECT id FROM stock_depot WHERE produit_id = ? AND depot_id = ? FOR UPDATE
                """, UUID.class, produitId, depotId).stream().findFirst()
                .orElseThrow(() -> ExceptionMetier.de(CodeErreur.CONFLIT_DONNEES));
    }

    public void exigerPrecision(UUID produitId, BigDecimal quantite) {
        Integer decimales = jdbc.queryForList("""
                SELECT um.precision_decimales FROM unite_mesure um
                JOIN produit p ON p.unite_id = um.id WHERE p.id = ?
                """, Integer.class, produitId).stream().findFirst()
                .orElseThrow(() -> ExceptionMetier.de(CodeErreur.RESSOURCE_INTROUVABLE));
        if (quantite.stripTrailingZeros().scale() > decimales) {
            throw Decimales.invalide("quantite",
                    "L'unite de ce produit accepte au plus " + decimales + " decimales.");
        }
    }

    private void exigerDepotActif(UUID depotId) {
        Boolean actif = jdbc.queryForList("""
                SELECT EXISTS(SELECT 1 FROM depot WHERE id = ? AND actif)
                """, Boolean.class, depotId).stream().findFirst().orElse(Boolean.FALSE);
        if (!Boolean.TRUE.equals(actif)) {
            throw Decimales.invalide("depotId", "Ce depot n'est pas actif.");
        }
    }

    private Instant lireDate(String valeur) {
        if (valeur == null || valeur.isBlank()) {
            return Instant.now();
        }
        try {
            return Instant.parse(valeur);
        } catch (DateTimeParseException e) {
            throw Decimales.invalide("dateOperation", "La date doit etre en ISO 8601 UTC.");
        }
    }

    private MouvementStockReponse ecrireMouvement(UUID stockId, String type, BigDecimal deltaPhysique,
            BigDecimal deltaControle, BigDecimal deltaBloque, BigDecimal coutUnitaire,
            BigDecimal deltaValeur, String motif, String typeSource, UUID idSource,
            UUID auteurId, Instant dateOperation, BigDecimal cumpApres) {
        UUID id = jdbc.queryForObject("SELECT uuidv7()", UUID.class);
        jdbc.update("""
                INSERT INTO mouvement_stock (id, stock_depot_id, type, delta_physique, delta_controle,
                                             delta_bloque, cout_unitaire, delta_valeur, motif,
                                             type_source, id_source, date_operation, date_validation, auteur_id)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, NOW(), ?)
                """, id, stockId, type, deltaPhysique, deltaControle, deltaBloque, coutUnitaire,
                deltaValeur, motif, typeSource, idSource, Timestamp.from(dateOperation), auteurId);
        return new MouvementStockReponse(id, stockId, type, deltaPhysique.toPlainString(),
                deltaValeur.toPlainString(), cumpApres.toPlainString());
    }
}
