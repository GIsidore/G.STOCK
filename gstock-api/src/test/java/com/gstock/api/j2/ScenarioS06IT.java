package com.gstock.api.j2;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.gstock.api.IntegrationTestBase;
import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

/** S-06 : régularisation +1 puis sortie en une transaction, autorisée sur place (RG-STK-004). */
class ScenarioS06IT extends IntegrationTestBase {

    @Test
    void une_regularisation_autorisee_corrige_puis_sort_en_une_seule_transaction() throws Exception {
        String jeton = connexion();
        UUID auteur = JeuDonneesJ2.administrateur(jdbc);
        String depot = JeuDonneesJ2.depotPrincipal(jdbc);
        UUID produit = JeuDonneesJ2.creerProduit(
                jdbc, "S06-" + JeuDonneesJ2.nouvelId(), "STOCKABLE", "150000.00");
        UUID stock = JeuDonneesJ2.nouvelId();
        jdbc.update("""
                INSERT INTO stock_depot (id, produit_id, depot_id, quantite_physique, valeur_stock, cump)
                VALUES (?, ?, ?, 0, 0, 0)
                """, stock, produit, UUID.fromString(depot));
        UUID vente = JeuDonneesJ2.creerVente(jdbc, produit, UUID.fromString(depot), "1");

        UUID approbateur = JeuDonneesJ2.nouvelId();
        jdbc.update("""
                INSERT INTO utilisateur (id, identifiant, nom_complet, mot_de_passe_hache)
                VALUES (?, ?, 'Responsable S06', 'inutilise')
                """, approbateur, "s06-resp-" + approbateur);
        jdbc.update("""
                INSERT INTO utilisateur_role (utilisateur_id, role_id)
                SELECT ?, id FROM role WHERE nom = 'RESPONSABLE'
                """, approbateur);

        var corps = Map.of(
                "quantite", "1",
                "motif", "Bien physiquement present, stock sous-estime",
                "approbateurId", approbateur.toString(),
                "produitId", produit.toString(),
                "idSource", vente.toString(),
                "depotId", depot);

        var refus = mockMvc.perform(post("/api/v1/stock/regularisations")
                        .header("Authorization", "Bearer " + jeton)
                        .header("Idempotency-Key", "j4-s06-refus-" + vente)
                        .contentType(APPLICATION_JSON)
                        .content(JeuDonneesJ2.corps(objectMapper, Map.of(
                                "quantite", "1",
                                "motif", "Bien physiquement present, stock sous-estime",
                                "produitId", produit.toString(),
                                "idSource", vente.toString(),
                                "depotId", depot))))
                .andReturn();
        assertThat(refus.getResponse().getStatus()).isEqualTo(400);

        var succes = mockMvc.perform(post("/api/v1/stock/regularisations")
                        .header("Authorization", "Bearer " + jeton)
                        .header("Idempotency-Key", "j4-s06-ok-" + vente)
                        .contentType(APPLICATION_JSON)
                        .content(JeuDonneesJ2.corps(objectMapper, corps)))
                .andReturn();
        assertThat(succes.getResponse().getStatus()).as(succes.getResponse().getContentAsString()).isEqualTo(200);
        JsonNode reponse = objectMapper.readTree(succes.getResponse().getContentAsString());
        assertThat(reponse.get("stockFinal").asText()).isEqualTo("0.000");

        Map<String, Object> etat = jdbc.queryForMap("""
                SELECT quantite_physique, quantite_reservee, valeur_stock FROM stock_depot WHERE id = ?
                """, stock);
        assertThat((BigDecimal) etat.get("quantite_physique")).isEqualByComparingTo("0");
        assertThat((BigDecimal) etat.get("valeur_stock")).isEqualByComparingTo("0");

        Integer mouvements = jdbc.queryForObject("""
                SELECT count(*) FROM mouvement_stock WHERE stock_depot_id = ?
                AND type IN ('REGULARISATION', 'SORTIE_LIVRAISON')
                """, Integer.class, stock);
        assertThat(mouvements).as("correction puis sortie").isEqualTo(2);
    }
}
