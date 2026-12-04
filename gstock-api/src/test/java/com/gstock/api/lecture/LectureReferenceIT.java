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

/** Lecture des références nécessaires aux écrans de recette (J10, interface métier). */
class LectureReferenceIT extends IntegrationTestBase {

    @Autowired
    private PasswordEncoder encodeur;

    private final UUID produit = UUID.randomUUID();
    private final UUID client = UUID.randomUUID();
    private final UUID vente = UUID.randomUUID();

    @Test
    void catalogue_liste_les_produits_actifs_pour_le_choix_dans_une_vente() throws Exception {
        preparerJeu();
        String jeton = connexion();

        mockMvc.perform(get("/api/v1/products").header("Authorization", "Bearer " + jeton))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == '" + produit + "')].nom").value("Produit interface"))
                .andExpect(jsonPath("$[?(@.id == '" + produit + "')].prixStandard").exists());
    }

    @Test
    void liste_des_clients_et_des_depots_pour_les_formulaires() throws Exception {
        preparerJeu();
        String jeton = connexion();

        mockMvc.perform(get("/api/v1/clients").header("Authorization", "Bearer " + jeton))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == '" + client + "')].nom").value("Client interface"));
        mockMvc.perform(get("/api/v1/depots").header("Authorization", "Bearer " + jeton))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].code").value("PRINCIPAL"));
    }

    @Test
    void liste_des_ventes_expose_le_statut_sans_mot_de_passe_ni_trace_technique() throws Exception {
        preparerJeu();
        String jeton = connexion();

        String corps = mockMvc.perform(get("/api/v1/sales").header("Authorization", "Bearer " + jeton))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == '" + vente + "')].statut").value("VALIDEE"))
                .andReturn().getResponse().getContentAsString();
        org.assertj.core.api.Assertions.assertThat(corps).doesNotContain("motDePasse", "jeton");
    }

    @Test
    void la_liste_des_ventes_est_limitee_aux_depots_du_perimetre() throws Exception {
        preparerJeu();
        UUID depotAutre = JeuDonneesJ7.creerDepot(jdbc,
                "IF-" + JeuDonneesJ7.nouvelId().toString().substring(24));
        UUID venteAutre = UUID.randomUUID();
        String suffixe = venteAutre.toString().replace("-", "").substring(0, 8);
        jdbc.execute("""
                BEGIN;
                INSERT INTO vente (id, numero, statut, mode_reglement, total, client_id, categorie_commerciale_id)
                VALUES ('%s', 'IF-V-%s', 'VALIDEE', 'COMPTANT', 15000, '%s',
                        '00000000-0000-7000-8000-000000000021');
                INSERT INTO ligne_vente (id, vente_id, produit_id, depot_id, quantite_saisie,
                                         facteur_conversion, quantite_base, prix_initial, net)
                VALUES ('%s', '%s', '%s', '%s', 1, 1, 1, 15000, 15000);
                COMMIT;
                """.formatted(venteAutre, suffixe, client, UUID.randomUUID(), venteAutre, produit, depotAutre));

        UUID vendeur = JeuDonneesJ7.creerUtilisateur(jdbc, encodeur.encode(MOT_DE_PASSE_TEST),
                "VENDEUR", "if-vendeur-" + JeuDonneesJ7.nouvelId());
        JeuDonneesJ7.autoriserDepot(jdbc, vendeur, JeuDonneesJ7.depotPrincipal(jdbc));
        String identifiant = jdbc.queryForObject(
                "SELECT identifiant FROM utilisateur WHERE id = ?", String.class, vendeur);
        String jeton = JeuDonneesJ7.connexion(mockMvc, objectMapper, identifiant, MOT_DE_PASSE_TEST);

        String corps = mockMvc.perform(get("/api/v1/sales").header("Authorization", "Bearer " + jeton))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(corps).contains(vente.toString()).doesNotContain(venteAutre.toString());
    }

    private void preparerJeu() {
        String suffixe = produit.toString().replace("-", "").substring(0, 8);
        UUID ligne = UUID.randomUUID();
        // Une vente VALIDEE doit avoir au moins une ligne dans la meme transaction.
        jdbc.execute("""
                BEGIN;
                INSERT INTO produit (id, code, nom, type, prix_standard, categorie_id, unite_id)
                VALUES ('%s', 'IF-P-%s', 'Produit interface', 'STOCKABLE', 15000,
                        '00000000-0000-7000-8000-000000000023', '00000000-0000-7000-8000-000000000024');
                INSERT INTO client (id, code, nom, categorie_commerciale_id)
                VALUES ('%s', 'IF-C-%s', 'Client interface', '00000000-0000-7000-8000-000000000021');
                INSERT INTO vente (id, numero, statut, mode_reglement, total, client_id, categorie_commerciale_id)
                VALUES ('%s', 'IF-V-%s', 'VALIDEE', 'COMPTANT', 15000, '%s',
                        '00000000-0000-7000-8000-000000000021');
                INSERT INTO ligne_vente (id, vente_id, produit_id, depot_id, quantite_saisie,
                                         facteur_conversion, quantite_base, prix_initial, net)
                VALUES ('%s', '%s', '%s', '00000000-0000-7000-8000-000000000011',
                        1, 1, 1, 15000, 15000);
                COMMIT;
                """.formatted(produit, suffixe, client, suffixe, vente, suffixe, client,
                        ligne, vente, produit));
    }
}
