package com.gstock.api.j7;

import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.gstock.api.j5.JeuDonneesJ5;
import java.math.BigDecimal;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.ObjectMapper;

/** Fixtures J7 : identifiants uniques, aucun test ne dépend d'un autre. */
public final class JeuDonneesJ7 {

    private static final String CATEGORIE_DETAIL = "00000000-0000-7000-8000-000000000021";

    private JeuDonneesJ7() {
    }

    public static UUID nouvelId() {
        return JeuDonneesJ5.nouvelId();
    }

    public static String corps(ObjectMapper mapper, Object valeur) {
        return JeuDonneesJ5.corps(mapper, valeur);
    }

    public static UUID administrateur(JdbcTemplate jdbc) {
        return JeuDonneesJ5.administrateur(jdbc);
    }

    public static UUID depotPrincipal(JdbcTemplate jdbc) {
        return JeuDonneesJ5.depotPrincipal(jdbc);
    }

    public static UUID creerDepot(JdbcTemplate jdbc, String code) {
        UUID id = nouvelId();
        jdbc.update("INSERT INTO depot (id, code, nom) VALUES (?, ?, ?)", id, code, "Dépôt " + code);
        return id;
    }

    public static void autoriserDepot(JdbcTemplate jdbc, UUID utilisateur, UUID depot) {
        jdbc.update("INSERT INTO utilisateur_depot (utilisateur_id, depot_id) VALUES (?, ?)",
                utilisateur, depot);
    }

    public static UUID creerClient(JdbcTemplate jdbc, String plafond) {
        return JeuDonneesJ5.creerClient(jdbc, plafond);
    }

    public static UUID creerProduit(JdbcTemplate jdbc, String prix) {
        return JeuDonneesJ5.creerProduit(jdbc, prix);
    }

    public static UUID creerStock(JdbcTemplate jdbc, UUID produit, UUID depot, String quantite,
            String cout, UUID auteur) {
        return JeuDonneesJ5.creerStock(jdbc, produit, depot, quantite, cout, auteur);
    }

    /** Utilisateur authentifiable, avec un rôle et un vrai hash BCrypt. */
    public static UUID creerUtilisateur(JdbcTemplate jdbc, String motDePasseHache, String role,
            String identifiant) {
        UUID id = nouvelId();
        jdbc.update("""
                INSERT INTO utilisateur (id, identifiant, nom_complet, mot_de_passe_hache)
                VALUES (?, ?, ?, ?)
                """, id, identifiant, "Utilisateur J7 " + role, motDePasseHache);
        jdbc.update("INSERT INTO utilisateur_role (utilisateur_id, role_id) SELECT ?, id FROM role WHERE nom = ?",
                id, role);
        return id;
    }

    public static String connexion(MockMvc mockMvc, ObjectMapper objectMapper,
            String identifiant, String motDePasse) throws Exception {
        var reponse = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(APPLICATION_JSON)
                        .content("{\"identifiant\":\"" + identifiant
                                + "\",\"motDePasse\":\"" + motDePasse + "\"}"))
                .andReturn();
        return objectMapper.readTree(reponse.getResponse().getContentAsString()).get("jeton").asText();
    }

    public static UUID creerVenteBrouillon(JdbcTemplate jdbc, UUID client, String total) {
        UUID vente = nouvelId();
        jdbc.update("""
                INSERT INTO vente (id, numero, statut, mode_reglement, categorie_commerciale_id,
                                   total, client_id, nom_client_copie)
                VALUES (?, ?, 'BROUILLON', 'COMPTANT', ?, ?, ?, 'Client J7')
                """, vente, "J7-" + vente.toString().substring(24),
                UUID.fromString(CATEGORIE_DETAIL), new BigDecimal(total), client);
        return vente;
    }

    public static UUID insererLivraison(JdbcTemplate jdbc, UUID vente, String numero) {
        UUID id = nouvelId();
        jdbc.update("""
                INSERT INTO livraison (id, numero, vente_id, date_livraison)
                VALUES (?, ?, ?, NOW())
                """, id, numero, vente);
        return id;
    }

    public static UUID insererRetour(JdbcTemplate jdbc, UUID vente, String numero) {
        UUID id = nouvelId();
        jdbc.update("""
                INSERT INTO retour_client (id, numero, vente_id, statut, motif)
                VALUES (?, ?, ?, 'CONTROLE', 'Retour pour impression')
                """, id, numero, vente);
        return id;
    }

    /** Vente historique déjà validée et réservée, sans aucun paiement. */
    public static UUID creerVenteValideeSansPaiement(JdbcTemplate jdbc, UUID client, UUID produit,
            UUID depot, String montant, String jours) {
        UUID vente = nouvelId();
        new TransactionTemplate(new DataSourceTransactionManager(jdbc.getDataSource()))
                .executeWithoutResult(etat -> {
                    jdbc.update("""
                            INSERT INTO vente (id, numero, statut, mode_reglement, categorie_commerciale_id,
                                               total, client_id, nom_client_copie, date_validation, cree_le)
                            VALUES (?, ?, 'VALIDEE', 'CREDIT', ?, ?, ?, 'Client J7',
                                    NOW() - make_interval(days => ?::int), NOW() - make_interval(days => ?::int))
                            """, vente, "J7-" + vente.toString().substring(24),
                            UUID.fromString(CATEGORIE_DETAIL), new BigDecimal(montant), client, jours, jours);
                    UUID ligne = nouvelId();
                    jdbc.update("""
                            INSERT INTO ligne_vente (id, vente_id, produit_id, depot_id, quantite_saisie,
                                                     facteur_conversion, quantite_base, prix_initial, net,
                                                     cout_reference)
                            VALUES (?, ?, ?, ?, 1, 1, 1, ?, ?, 25000)
                            """, ligne, vente, produit, depot, new BigDecimal(montant),
                            new BigDecimal(montant));
                    UUID stock = jdbc.queryForObject("""
                            SELECT id FROM stock_depot WHERE produit_id = ? AND depot_id = ?
                            """, UUID.class, produit, depot);
                    jdbc.update("""
                            INSERT INTO reservation (id, stock_depot_id, ligne_vente_id, quantite, statut)
                            VALUES (uuidv7(), ?, ?, 1, 'ACTIVE')
                            """, stock, ligne);
                    jdbc.update("""
                            UPDATE stock_depot SET quantite_reservee = quantite_reservee + 1,
                                                   version = version + 1 WHERE id = ?
                            """, stock);
                });
        return vente;
    }

    public static void ajouterLigne(JdbcTemplate jdbc, UUID vente, UUID produit, UUID depot,
            String quantite, String net) {
        BigDecimal valeur = new BigDecimal(quantite);
        jdbc.update("""
                INSERT INTO ligne_vente (id, vente_id, produit_id, depot_id, quantite_saisie,
                                         facteur_conversion, quantite_base, prix_initial, net)
                VALUES (?, ?, ?, ?, ?, 1, ?, ?, ?)
                """, nouvelId(), vente, produit, depot, valeur, valeur,
                new BigDecimal(net), new BigDecimal(net));
    }
}
