package com.gstock.api.j2;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.JdbcTemplate;

/** Fixtures J2, toutes avec un identifiant unique : aucun test ne dépend d'un autre test. */
final class JeuDonneesJ2 {

    private static final String CATEGORIE_PRODUIT = "00000000-0000-7000-8000-000000000023";
    private static final String UNITE_PIECE = "00000000-0000-7000-8000-000000000024";
    private static final String CATEGORIE_COMMERCIALE = "00000000-0000-7000-8000-000000000021";
    private static final AtomicLong SEQUENCE = new AtomicLong();

    private JeuDonneesJ2() {
    }

    /** UUID v7 de test : la version 7 est visible dans le premier chiffre du troisième groupe. */
    static UUID nouvelId() {
        long valeur = (System.nanoTime() ^ SEQUENCE.incrementAndGet()) & 0xFFFF_FFFF_FFFFL;
        return UUID.fromString(String.format("00000000-0000-7000-8000-%012x", valeur));
    }

    static String corps(ObjectMapper mapper, Object valeur) {
        try {
            return mapper.writeValueAsString(valeur);
        } catch (JacksonException e) {
            throw new IllegalStateException("Impossible de sérialiser la requête de test", e);
        }
    }

    static UUID administrateur(JdbcTemplate jdbc) {
        return jdbc.queryForObject("SELECT id FROM utilisateur WHERE identifiant = 'admin'", UUID.class);
    }

    static String depotPrincipal(JdbcTemplate jdbc) {
        return jdbc.queryForObject("SELECT id::text FROM depot WHERE code = 'PRINCIPAL'", String.class);
    }

    static String categorieProduit() {
        return CATEGORIE_PRODUIT;
    }

    static String unitePiece() {
        return UNITE_PIECE;
    }

    static UUID creerDepot(JdbcTemplate jdbc, String code) {
        UUID id = nouvelId();
        jdbc.update("INSERT INTO depot (id, code, nom, actif) VALUES (?, ?, ?, TRUE)",
                id, code, "Dépôt de test " + code);
        return id;
    }

    static UUID creerProduit(JdbcTemplate jdbc, String code, String type, String prixStandard) {
        UUID id = nouvelId();
        jdbc.update("""
                INSERT INTO produit (id, code, nom, type, prix_standard, categorie_id, unite_id)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """, id, code, "Produit de test " + code, type,
                new BigDecimal(prixStandard), UUID.fromString(CATEGORIE_PRODUIT), UUID.fromString(UNITE_PIECE));
        return id;
    }

    /** Crée un stock cohérent : projection + mouvement source unique (M-02). */
    static UUID creerStock(JdbcTemplate jdbc, UUID produit, UUID depot, String quantite,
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
                """, nouvelId(), stock, qte, cout.setScale(4, RoundingMode.HALF_UP), valeur, nouvelId(), auteur);
        return stock;
    }

    /** Vente en brouillon avec une ligne : la validation est précisément ce que le test exerce. */
    static UUID creerVente(JdbcTemplate jdbc, UUID produit, UUID depot, String quantite) {
        UUID vente = nouvelId();
        UUID ligne = nouvelId();
        BigDecimal qte = new BigDecimal(quantite);
        jdbc.update("""
                INSERT INTO vente (id, numero, statut, mode_reglement, categorie_commerciale_id, total)
                VALUES (?, ?, 'BROUILLON', 'COMPTANT', ?, 150000.00)
                """, vente, "TEST-" + vente.toString().substring(24), UUID.fromString(CATEGORIE_COMMERCIALE));
        jdbc.update("""
                INSERT INTO ligne_vente (id, vente_id, produit_id, depot_id, quantite_saisie,
                                         facteur_conversion, quantite_base, prix_initial, net)
                VALUES (?, ?, ?, ?, ?, 1, ?, 150000.00, 150000.00)
                """, ligne, vente, produit, depot, qte, qte);
        return vente;
    }
}
