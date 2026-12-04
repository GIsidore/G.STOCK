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

/** S-12 : physique 3, réservé 3, comptage 2 ; la ligne passe À_APPROVISIONNER avant l'ajustement. */
class ScenarioS12IT extends IntegrationTestBase {

    @Test
    void la_desaffectation_precede_l_ajustement_negatif_sans_stock_negatif() throws Exception {
        String jeton = connexion();
        UUID auteur = JeuDonneesJ2.administrateur(jdbc);
        String depot = JeuDonneesJ2.depotPrincipal(jdbc);
        UUID produit = JeuDonneesJ2.creerProduit(
                jdbc, "S12-" + JeuDonneesJ2.nouvelId(), "STOCKABLE", "150000.00");
        UUID stock = JeuDonneesJ2.creerStock(jdbc, produit, UUID.fromString(depot), "3", "100000.0000", auteur);
        UUID vente = JeuDonneesJ2.creerVente(jdbc, produit, UUID.fromString(depot), "3");
        var validation = mockMvc.perform(post("/api/v1/sales/" + vente + "/validate")
                        .header("Authorization", "Bearer " + jeton)
                        .header("Idempotency-Key", "j4-s12-val-" + vente)
                        .contentType(APPLICATION_JSON).content("{}"))
                .andReturn();
        assertThat(validation.getResponse().getStatus()).isEqualTo(200);

        UUID ligne = jdbc.queryForObject(
                "SELECT id FROM ligne_vente WHERE vente_id = ?", UUID.class, vente);
        UUID reservation = jdbc.queryForObject(
                "SELECT id FROM reservation WHERE ligne_vente_id = ?", UUID.class, ligne);

        var desaffectation = mockMvc.perform(post("/api/v1/stock/reservations/" + reservation + "/deallocate")
                        .header("Authorization", "Bearer " + jeton)
                        .header("Idempotency-Key", "j4-s12-des-" + vente)
                        .contentType(APPLICATION_JSON)
                        .content(JeuDonneesJ2.corps(objectMapper, Map.of(
                                "quantite", "1",
                                "motif", "Inventaire： une unite manquante"))))
                .andReturn();
        assertThat(desaffectation.getResponse().getStatus())
                .as(desaffectation.getResponse().getContentAsString()).isEqualTo(200);
        JsonNode apres = objectMapper.readTree(desaffectation.getResponse().getContentAsString());
        assertThat(apres.get("statutLigne").asText()).isEqualTo("A_APPROVISIONNER");

        String statut = jdbc.queryForObject(
                "SELECT statut_livraison FROM ligne_vente WHERE id = ?", String.class, ligne);
        assertThat(statut).isEqualTo("A_APPROVISIONNER");
        Integer traces = jdbc.queryForObject(
                "SELECT count(*) FROM desaffectation_reservation WHERE reservation_id = ?",
                Integer.class, reservation);
        assertThat(traces).isEqualTo(1);

        var ajustement = mockMvc.perform(post("/api/v1/stock-movements")
                        .header("Authorization", "Bearer " + jeton)
                        .contentType(APPLICATION_JSON)
                        .content(JeuDonneesJ2.corps(objectMapper, Map.of(
                                "produitId", produit.toString(),
                                "depotId", depot,
                                "type", "AJUSTEMENT_NEGATIF",
                                "quantite", "1",
                                "motif", "Inventaire： une unite manquante",
                                "typeSource", "INVENTAIRE",
                                "idSource", vente.toString()))))
                .andReturn();
        assertThat(ajustement.getResponse().getStatus()).isEqualTo(201);

        Map<String, Object> etat = jdbc.queryForMap("""
                SELECT quantite_physique, quantite_reservee, valeur_stock FROM stock_depot WHERE id = ?
                """, stock);
        assertThat((BigDecimal) etat.get("quantite_physique")).isEqualByComparingTo("2");
        assertThat((BigDecimal) etat.get("quantite_reservee")).isEqualByComparingTo("2");
        assertThat((BigDecimal) etat.get("valeur_stock")).isEqualByComparingTo("200000");
    }
}
