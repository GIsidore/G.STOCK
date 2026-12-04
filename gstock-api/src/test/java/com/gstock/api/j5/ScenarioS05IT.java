package com.gstock.api.j5;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.gstock.api.IntegrationTestBase;
import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

/** S-05 : un excédent encaissé devient avance client, jamais du chiffre d'affaires (RG-PAI-008). */
class ScenarioS05IT extends IntegrationTestBase {

    @Test
    void un_excedent_paye_devient_une_avance_sans_creer_de_chiffre_d_affaires() throws Exception {
        String jeton = connexion();
        UUID auteur = JeuDonneesJ5.administrateur(jdbc);
        UUID depot = JeuDonneesJ5.depotPrincipal(jdbc);
        UUID client = JeuDonneesJ5.creerClient(jdbc, "500000");
        UUID produit = JeuDonneesJ5.creerProduit(jdbc, "100000");
        JeuDonneesJ5.creerStock(jdbc, produit, depot, "3", "80000", auteur);
        UUID vente = JeuDonneesJ5.creerVente(jdbc, client, produit, depot, "1", "100000", "CREDIT");
        JeuDonneesJ5.ouvrirSessionCaisse(jdbc, auteur, "0");

        assertThat(mockMvc.perform(post("/api/v1/sales/" + vente + "/validate")
                        .header("Authorization", "Bearer " + jeton)
                        .header("Idempotency-Key", "j5-s05-val-" + vente)
                        .contentType(APPLICATION_JSON).content("{}"))
                .andReturn().getResponse().getStatus()).isEqualTo(200);

        UUID paiement = JeuDonneesJ5.nouvelId();
        var reponse = mockMvc.perform(post("/api/v1/payments")
                        .header("Authorization", "Bearer " + jeton)
                        .header("Idempotency-Key", "j5-s05-pai-" + paiement)
                        .contentType(APPLICATION_JSON)
                        .content(JeuDonneesJ5.corps(objectMapper, Map.of(
                                "id", paiement.toString(),
                                "clientId", client.toString(),
                                "modePaiementCode", "ESPECES",
                                "montantRecu", "150000",
                                "venteId", vente.toString()))))
                .andReturn();
        assertThat(reponse.getResponse().getStatus()).as(reponse.getResponse().getContentAsString()).isEqualTo(201);
        JsonNode corps = objectMapper.readTree(reponse.getResponse().getContentAsString());
        assertThat(corps.get("montantImpute").asText()).isEqualTo("100000.00");
        assertThat(corps.get("montantAvance").asText()).isEqualTo("50000.00");

        Map<String, Object> paye = jdbc.queryForMap("""
                SELECT montant_recu, montant_impute, montant_rendu FROM paiement_client WHERE id = ?
                """, paiement);
        assertThat((BigDecimal) paye.get("montant_recu")).isEqualByComparingTo("150000");
        assertThat((BigDecimal) paye.get("montant_impute")).isEqualByComparingTo("100000");

        Integer affectations = jdbc.queryForObject("""
                SELECT count(*) FROM affectation_paiement WHERE paiement_id = ? AND vente_id = ? AND montant = 100000
                """, Integer.class, paiement, vente);
        assertThat(affectations).isEqualTo(1);
        Map<String, Object> avance = jdbc.queryForMap("""
                SELECT type, montant_initial, montant_restant FROM credit_client WHERE paiement_id = ?
                """, paiement);
        assertThat(avance.get("type")).isEqualTo("AVANCE");
        assertThat((BigDecimal) avance.get("montant_initial")).isEqualByComparingTo("50000");

        Integer factures = jdbc.queryForObject(
                "SELECT count(*) FROM facture WHERE vente_id = ?", Integer.class, vente);
        assertThat(factures).as("le paiement ne crée aucun chiffre d'affaires").isEqualTo(1);
        Integer caisse = jdbc.queryForObject("""
                SELECT count(*) FROM operation_caisse WHERE paiement_client_id = ? AND type = 'ENCAISSEMENT'
                """, Integer.class, paiement);
        assertThat(caisse).isEqualTo(1);
    }
}
