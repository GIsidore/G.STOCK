package com.gstock.api.j3;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

/** Fixtures J3 : identifiants uniques, aucun test ne dépend d'un autre. */
final class JeuDonneesJ3 {

    private static final String CATEGORIE_PRODUIT = "00000000-0000-7000-8000-000000000023";
    private static final String UNITE_PIECE = "00000000-0000-7000-8000-000000000024";
    private static final AtomicLong SEQUENCE = new AtomicLong();

    private JeuDonneesJ3() {
    }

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

    static UUID creerProduit(JdbcTemplate jdbc, String code, String prixStandard) {
        UUID id = nouvelId();
        jdbc.update("""
                INSERT INTO produit (id, code, nom, type, prix_standard, categorie_id, unite_id)
                VALUES (?, ?, ?, 'STOCKABLE', ?, ?, ?)
                """, id, code, "Produit J3 " + code, new java.math.BigDecimal(prixStandard),
                UUID.fromString(CATEGORIE_PRODUIT), UUID.fromString(UNITE_PIECE));
        return id;
    }

    static UUID creerFournisseur(JdbcTemplate jdbc, String code) {
        UUID id = nouvelId();
        jdbc.update("INSERT INTO fournisseur (id, code, nom, actif) VALUES (?, ?, ?, TRUE)",
                id, code, "Fournisseur J3 " + code);
        return id;
    }

    static String code(String prefixe) {
        return prefixe + nouvelId().toString().substring(24);
    }
}
