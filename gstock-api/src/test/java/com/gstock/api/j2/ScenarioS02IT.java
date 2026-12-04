package com.gstock.api.j2;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.gstock.api.IntegrationTestBase;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MvcResult;

/** S-02 : une réponse perdue renvoyée avec la même clé rend la même vente, sans doublon (RG-GEN-006). */
class ScenarioS02IT extends IntegrationTestBase {

    @Test
    void un_rejeu_avec_la_meme_cle_rend_la_meme_vente_sans_double_mouvement() throws Exception {
        String jeton = connexion();
        UUID auteur = JeuDonneesJ2.administrateur(jdbc);
        String depot = JeuDonneesJ2.depotPrincipal(jdbc);
        UUID produit = JeuDonneesJ2.creerProduit(
                jdbc, "S02-" + JeuDonneesJ2.nouvelId(), "STOCKABLE", "150000.00");
        UUID stock = JeuDonneesJ2.creerStock(jdbc, produit, UUID.fromString(depot), "2", "100000.0000", auteur);
        UUID vente = JeuDonneesJ2.creerVente(jdbc, produit, UUID.fromString(depot), "1");
        String cle = "j4-s02-" + vente;

        MvcResult premier = valider(jeton, vente, cle);
        MvcResult rejeu = valider(jeton, vente, cle);

        assertThat(premier.getResponse().getStatus()).isEqualTo(200);
        assertThat(rejeu.getResponse().getStatus()).isEqualTo(200);
        assertThat(rejeu.getResponse().getContentAsString())
                .as("la même réponse est renvoyée")
                .isEqualTo(premier.getResponse().getContentAsString());

        Integer reservations = jdbc.queryForObject("""
                SELECT count(*) FROM reservation r JOIN ligne_vente l ON l.id = r.ligne_vente_id
                WHERE l.vente_id = ? AND r.statut = 'ACTIVE'
                """, Integer.class, vente);
        assertThat(reservations).isEqualTo(1);
        Integer factures = jdbc.queryForObject(
                "SELECT count(*) FROM facture WHERE vente_id = ?", Integer.class, vente);
        assertThat(factures).isEqualTo(1);
        Integer sorties = jdbc.queryForObject("""
                SELECT count(*) FROM mouvement_stock
                WHERE stock_depot_id = ? AND type = 'SORTIE_LIVRAISON'
                """, Integer.class, stock);
        assertThat(sorties).as("la validation réserve sans sortie de stock").isZero();
    }

    private MvcResult valider(String jeton, UUID vente, String cle) throws Exception {
        return mockMvc.perform(post("/api/v1/sales/" + vente + "/validate")
                        .header("Authorization", "Bearer " + jeton)
                        .header("Idempotency-Key", cle)
                        .header("X-Correlation-Id", cle)
                        .contentType(APPLICATION_JSON)
                        .content("{}"))
                .andReturn();
    }
}
