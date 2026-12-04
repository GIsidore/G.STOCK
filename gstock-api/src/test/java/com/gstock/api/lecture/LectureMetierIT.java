package com.gstock.api.lecture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.gstock.api.IntegrationTestBase;
import com.gstock.api.j7.JeuDonneesJ7;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;

/** Lectures nécessaires aux écrans achats, paiements, retours et caisse (tranche interface 2). */
class LectureMetierIT extends IntegrationTestBase {

    @Autowired
    private PasswordEncoder encodeur;

    private final UUID suffixe = UUID.randomUUID();
    private final UUID produit = UUID.randomUUID();
    private final UUID fournisseur = UUID.randomUUID();
    private final UUID achat = UUID.randomUUID();
    private final UUID ligneAchat = UUID.randomUUID();
    private final UUID client = UUID.randomUUID();
    private final UUID vente = UUID.randomUUID();
    private final UUID ligneVente = UUID.randomUUID();
    private final UUID caisse = UUID.randomUUID();
    private final UUID session = UUID.randomUUID();

    @Test
    void references_achats_et_modes_de_paiement_pour_les_formulaires() throws Exception {
        preparerJeu();
        String jeton = connexion();

        mockMvc.perform(get("/api/v1/suppliers").header("Authorization", "Bearer " + jeton))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == '" + fournisseur + "')].nom").value("Fournisseur interface"));
        mockMvc.perform(get("/api/v1/payment-methods").header("Authorization", "Bearer " + jeton))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.code == 'ESPECES')].libelle").exists());
        mockMvc.perform(get("/api/v1/purchases").header("Authorization", "Bearer " + jeton))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == '" + achat + "')].statut").value("BROUILLON"));
        mockMvc.perform(get("/api/v1/purchases/" + achat + "/lines")
                        .header("Authorization", "Bearer " + jeton))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(ligneAchat.toString()))
                .andExpect(jsonPath("$[0].produitId").value(produit.toString()))
                .andExpect(jsonPath("$[0].quantiteCommandee").exists());
    }

    @Test
    void lignes_de_vente_exposent_ce_qu_il_faut_pour_un_retour() throws Exception {
        preparerJeu();
        String jeton = connexion();

        mockMvc.perform(get("/api/v1/sales/" + vente + "/lines").header("Authorization", "Bearer " + jeton))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(ligneVente.toString()))
                .andExpect(jsonPath("$[0].produitId").value(produit.toString()))
                .andExpect(jsonPath("$[0].quantiteBase").exists())
                .andExpect(jsonPath("$[0].net").exists());
    }

    @Test
    void session_de_caisse_ouverte_est_lue_pour_la_cloture() throws Exception {
        preparerJeu();
        String jeton = connexion();

        mockMvc.perform(get("/api/v1/cash-sessions/active").header("Authorization", "Bearer " + jeton))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(session.toString()))
                .andExpect(jsonPath("$[0].fondInitial").exists());
    }

    @Test
    void lignes_de_vente_sont_cachees_hors_du_perimetre_de_depots() throws Exception {
        preparerJeu();
        UUID depotAutre = JeuDonneesJ7.creerDepot(jdbc, "IF2-" + suffixe.toString().substring(24));
        UUID vendeur = JeuDonneesJ7.creerUtilisateur(jdbc, encodeur.encode(MOT_DE_PASSE_TEST),
                "VENDEUR", "if2-vendeur-" + suffixe);
        JeuDonneesJ7.autoriserDepot(jdbc, vendeur, depotAutre);
        String identifiant = jdbc.queryForObject(
                "SELECT identifiant FROM utilisateur WHERE id = ?", String.class, vendeur);
        String jeton = JeuDonneesJ7.connexion(mockMvc, objectMapper, identifiant, MOT_DE_PASSE_TEST);

        String corps = mockMvc.perform(get("/api/v1/sales/" + vente + "/lines")
                        .header("Authorization", "Bearer " + jeton))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(corps).isEqualTo("[]");
    }

    @Test
    void liste_des_ventes_expose_le_client_pour_laffectation_dun_paiement() throws Exception {
        preparerJeu();
        String jeton = connexion();

        mockMvc.perform(get("/api/v1/sales").header("Authorization", "Bearer " + jeton))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == '" + vente + "')].clientId").value(client.toString()));
    }

    private void preparerJeu() {
        String cle = suffixe.toString().replace("-", "").substring(0, 8);
        UUID administrateur = jdbc.queryForObject(
                "SELECT id FROM utilisateur WHERE identifiant = 'admin'", UUID.class);
        jdbc.execute("""
                BEGIN;
                INSERT INTO produit (id, code, nom, type, prix_standard, categorie_id, unite_id)
                VALUES ('%s', 'IF2-P-%s', 'Produit interface 2', 'STOCKABLE', 15000,
                        '00000000-0000-7000-8000-000000000023', '00000000-0000-7000-8000-000000000024');
                INSERT INTO fournisseur (id, code, nom) VALUES ('%s', 'IF2-F-%s', 'Fournisseur interface');
                INSERT INTO achat (id, numero, total, fournisseur_id)
                VALUES ('%s', 'IF2-A-%s', 15000, '%s');
                INSERT INTO ligne_achat (id, achat_id, produit_id, quantite_commandee,
                                         facteur_conversion, prix_unitaire)
                VALUES ('%s', '%s', '%s', 1, 1, 15000);
                INSERT INTO client (id, code, nom, categorie_commerciale_id)
                VALUES ('%s', 'IF2-C-%s', 'Client interface 2', '00000000-0000-7000-8000-000000000021');
                INSERT INTO vente (id, numero, statut, mode_reglement, total, client_id, categorie_commerciale_id)
                VALUES ('%s', 'IF2-V-%s', 'VALIDEE', 'COMPTANT', 15000, '%s',
                        '00000000-0000-7000-8000-000000000021');
                INSERT INTO ligne_vente (id, vente_id, produit_id, depot_id, quantite_saisie,
                                         facteur_conversion, quantite_base, prix_initial, net)
                VALUES ('%s', '%s', '%s', '00000000-0000-7000-8000-000000000011',
                        1, 1, 1, 15000, 15000);
                INSERT INTO caisse (id, code, nom) VALUES ('%s', 'IF2-CA-%s', 'Caisse interface');
                INSERT INTO session_caisse (id, caisse_id, responsable_id, fond_initial)
                VALUES ('%s', '%s', '%s', 50000);
                COMMIT;
                """.formatted(produit, cle, fournisseur, cle, achat, cle, fournisseur,
                        ligneAchat, achat, produit, client, cle, vente, cle, client,
                        ligneVente, vente, produit, caisse, cle, session, caisse, administrateur));
    }
}
