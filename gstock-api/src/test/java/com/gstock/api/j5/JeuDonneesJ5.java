package com.gstock.api.j5;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

/** Fixtures J5, toutes avec un identifiant unique : aucun test ne dépend d'un autre test. */
public final class JeuDonneesJ5 {

    private static final String CATEGORIE_PRODUIT = "00000000-0000-7000-8000-000000000023";
    private static final String UNITE_PIECE = "00000000-0000-7000-8000-000000000024";
    private static final String CATEGORIE_DETAIL = "00000000-0000-7000-8000-000000000021";
    private static final String CAISSE = "00000000-0000-7000-8000-000000000012";
    private static final AtomicLong SEQUENCE = new AtomicLong();

    private JeuDonneesJ5() {
    }

    public static UUID nouvelId() {
        long valeur = (System.nanoTime() ^ SEQUENCE.incrementAndGet()) & 0xFFFF_FFFF_FFFFL;
        return UUID.fromString(String.format("00000000-0000-7000-8000-%012x", valeur));
    }

    public static String corps(ObjectMapper mapper, Object valeur) {
        try {
            return mapper.writeValueAsString(valeur);
        } catch (JacksonException e) {
            throw new IllegalStateException("Impossible de sérialiser la requête de test", e);
        }
    }

    public static UUID administrateur(JdbcTemplate jdbc) {
        return jdbc.queryForObject("SELECT id FROM utilisateur WHERE identifiant = 'admin'", UUID.class);
    }

    public static UUID creerUtilisateurAvecRole(JdbcTemplate jdbc, String role) {
        UUID id = nouvelId();
        jdbc.update("""
                INSERT INTO utilisateur (id, identifiant, nom_complet, mot_de_passe_hache)
                VALUES (?, ?, 'Utilisateur J5', 'inutilise')
                """, id, "j5-" + role.toLowerCase() + "-" + id);
        jdbc.update("INSERT INTO utilisateur_role (utilisateur_id, role_id) SELECT ?, id FROM role WHERE nom = ?",
                id, role);
        return id;
    }

    public static UUID creerClient(JdbcTemplate jdbc, String plafond) {
        UUID id = nouvelId();
        jdbc.update("""
                INSERT INTO client (id, code, nom, plafond_credit, delai_paiement_jours,
                                    categorie_commerciale_id)
                VALUES (?, ?, ?, ?, 30, ?)
                """, id, "J5-" + id, "Client J5", new BigDecimal(plafond),
                UUID.fromString(CATEGORIE_DETAIL));
        return id;
    }

    public static UUID creerProduit(JdbcTemplate jdbc, String prixStandard) {
        UUID id = nouvelId();
        jdbc.update("""
                INSERT INTO produit (id, code, nom, type, prix_standard, categorie_id, unite_id)
                VALUES (?, ?, ?, 'STOCKABLE', ?, ?, ?)
                """, id, "J5P-" + id, "Produit J5", new BigDecimal(prixStandard),
                UUID.fromString(CATEGORIE_PRODUIT), UUID.fromString(UNITE_PIECE));
        return id;
    }

    public static UUID creerStock(JdbcTemplate jdbc, UUID produit, UUID depot, String quantite,
            String coutUnitaire, UUID auteur) {
        UUID stock = nouvelId();
        BigDecimal qte = new BigDecimal(quantite);
        BigDecimal cout = new BigDecimal(coutUnitaire);
        BigDecimal valeur = qte.multiply(cout).setScale(2, RoundingMode.HALF_UP);
        jdbc.update("""
                INSERT INTO stock_depot (id, produit_id, depot_id, quantite_physique, valeur_stock, cump)
                VALUES (?, ?, ?, ?, ?, ?)
                """, stock, produit, depot, qte, valeur, cout.setScale(4, RoundingMode.HALF_UP));
        jdbc.update("""
                INSERT INTO mouvement_stock (id, stock_depot_id, type, delta_physique, cout_unitaire,
                                             delta_valeur, type_source, id_source, date_operation,
                                             date_validation, auteur_id)
                VALUES (?, ?, 'ENTREE_STOCK_INITIAL', ?, ?, ?, 'STOCK_INITIAL', ?, NOW(), NOW(), ?)
                """, nouvelId(), stock, qte, cout.setScale(4, RoundingMode.HALF_UP), valeur,
                nouvelId(), auteur);
        return stock;
    }

    /** Vente en brouillon avec une ligne. Le total est celui que le test veut facturer. */
    public static UUID creerVente(JdbcTemplate jdbc, UUID client, UUID produit, UUID depot,
            String quantite, String total, String mode) {
        UUID vente = nouvelId();
        UUID ligne = nouvelId();
        jdbc.update("""
                INSERT INTO vente (id, numero, statut, mode_reglement, categorie_commerciale_id,
                                   total, client_id, nom_client_copie)
                VALUES (?, ?, 'BROUILLON', ?, ?, ?, ?, 'Client J5')
                """, vente, "TEST-" + vente.toString().substring(24), mode,
                UUID.fromString(CATEGORIE_DETAIL), new BigDecimal(total), client);
        jdbc.update("""
                INSERT INTO ligne_vente (id, vente_id, produit_id, depot_id, quantite_saisie,
                                         facteur_conversion, quantite_base, prix_initial, net)
                VALUES (?, ?, ?, ?, ?, 1, ?, ?, ?)
                """, ligne, vente, produit, depot, new BigDecimal(quantite), new BigDecimal(quantite),
                new BigDecimal(total), new BigDecimal(total));
        return vente;
    }

    public static UUID ligneVente(JdbcTemplate jdbc, UUID vente) {
        return jdbc.queryForObject("SELECT id FROM ligne_vente WHERE vente_id = ?", UUID.class, vente);
    }

    public static UUID creerSoldeInitial(JdbcTemplate jdbc, UUID client, String montant) {
        UUID id = nouvelId();
        jdbc.update("""
                INSERT INTO solde_initial (id, nature, client_id, montant, date_ouverture, date_echeance)
                VALUES (?, 'CREANCE_CLIENT', ?, ?, CURRENT_DATE, CURRENT_DATE + 30)
                """, id, client, new BigDecimal(montant));
        return id;
    }

    public static UUID ouvrirSessionCaisse(JdbcTemplate jdbc, UUID responsable, String fond) {
        UUID existante = jdbc.query("""
                SELECT id FROM session_caisse WHERE caisse_id = ? AND statut = 'OUVERTE' FOR UPDATE
                """, rs -> rs.next() ? UUID.fromString(rs.getString(1)) : null,
                UUID.fromString(CAISSE));
        if (existante != null) {
            return existante;
        }
        UUID id = nouvelId();
        jdbc.update("""
                INSERT INTO session_caisse (id, caisse_id, responsable_id, fond_initial)
                VALUES (?, ?, ?, ?)
                """, id, UUID.fromString(CAISSE), responsable, new BigDecimal(fond));
        return id;
    }

    public static void fixerAcompteMinimum(JdbcTemplate jdbc, String pourcentage) {
        jdbc.update("UPDATE parametre SET valeur = ? WHERE cle = 'ACOMPTE_MINIMUM_CREDIT'",
                pourcentage);
    }

    public static UUID depotPrincipal(JdbcTemplate jdbc) {
        return jdbc.queryForObject("SELECT id FROM depot WHERE code = 'PRINCIPAL'", UUID.class);
    }

    /** Deux tranches égales, posées directement comme si la vente avait été validée à crédit. */
    public static UUID creerEcheancier(JdbcTemplate jdbc, UUID vente, String montant) {
        UUID echeancier = nouvelId();
        BigDecimal total = new BigDecimal(montant);
        BigDecimal tranche = total.divide(BigDecimal.valueOf(2), 2, RoundingMode.HALF_UP);
        // Le controle de somme des tranches est un constraint trigger differe : les deux insertions
        // doivent etre commitees ensemble.
        jdbc.execute((ConnectionCallback<Void>) con -> {
            boolean autoCommit = con.getAutoCommit();
            con.setAutoCommit(false);
            try (var insertion = con.prepareStatement(
                    "INSERT INTO echeancier (id, vente_id, montant_total) VALUES (?, ?, ?)")) {
                insertion.setObject(1, echeancier);
                insertion.setObject(2, vente);
                insertion.setBigDecimal(3, total);
                insertion.executeUpdate();
            }
            try (var insertion = con.prepareStatement("""
                    INSERT INTO tranche (id, echeancier_id, rang, date_echeance, montant)
                    VALUES (?, ?, ?, CURRENT_DATE, ?), (?, ?, ?, CURRENT_DATE + 30, ?)
                    """)) {
                insertion.setObject(1, nouvelId());
                insertion.setObject(2, echeancier);
                insertion.setInt(3, 1);
                insertion.setBigDecimal(4, tranche);
                insertion.setObject(5, nouvelId());
                insertion.setObject(6, echeancier);
                insertion.setInt(7, 2);
                insertion.setBigDecimal(8, tranche);
                insertion.executeUpdate();
            }
            con.commit();
            con.setAutoCommit(autoCommit);
            return null;
        });
        return echeancier;
    }

    /** Retour accepté avec réduction de créance immuable, fiché à la vente. */
    public static UUID reduireCreanceParRetour(JdbcTemplate jdbc, UUID vente, UUID auteur, String montant) {
        UUID retour = nouvelId();
        UUID ligne = ligneVente(jdbc, vente);
        jdbc.update("""
                UPDATE ligne_vente SET quantite_livree = quantite_base, statut_livraison = 'LIVREE'
                WHERE id = ?
                """, ligne);
        jdbc.update("""
                INSERT INTO retour_client (id, numero, vente_id, statut, motif, controle_par)
                VALUES (?, ?, ?, 'ACCEPTE', 'Retour J5', ?)
                """, retour, "RET-" + retour.toString().substring(24), vente, auteur);
        jdbc.update("""
                INSERT INTO ligne_retour_client (id, retour_client_id, ligne_vente_id, quantite, decision)
                VALUES (?, ?, ?, 1, 'REMISE_EN_VENTE')
                """, nouvelId(), retour, ligne);
        jdbc.update("""
                INSERT INTO ajustement_creance (id, vente_id, retour_client_id, montant)
                VALUES (?, ?, ?, ?)
                """, nouvelId(), vente, retour, new BigDecimal(montant));
        return retour;
    }
}
