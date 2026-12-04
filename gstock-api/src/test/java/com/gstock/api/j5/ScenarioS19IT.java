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

/** S-19 : un paiement sur un solde d'ouverture ne crée aucun chiffre d'affaires (RG-OUV-002). */
class ScenarioS19IT extends IntegrationTestBase {

    @Test
    void un_paiement_sur_une_creance_d_ouverture_ne_genere_aucune_vente() throws Exception {
        String jeton = connexion();
        UUID client = JeuDonneesJ5.creerClient(jdbc, "0");
        UUID solde = JeuDonneesJ5.creerSoldeInitial(jdbc, client, "80000");
        UUID paiement = JeuDonneesJ5.nouvelId();
        Integer ventesAvant = jdbc.queryForObject("SELECT count(*) FROM vente", Integer.class);
        Integer facturesAvant = jdbc.queryForObject("SELECT count(*) FROM facture", Integer.class);

        var reponse = mockMvc.perform(post("/api/v1/payments")
                        .header("Authorization", "Bearer " + jeton)
                        .header("Idempotency-Key", "j5-s19-" + paiement)
                        .contentType(APPLICATION_JSON)
                        .content(JeuDonneesJ5.corps(objectMapper, Map.of(
                                "id", paiement.toString(),
                                "clientId", client.toString(),
                                "modePaiementCode", "VIREMENT",
                                "montantRecu", "50000",
                                "soldeInitialId", solde.toString(),
                                "reference", "VIR-S19-" + paiement))))
                .andReturn();
        assertThat(reponse.getResponse().getStatus()).as(reponse.getResponse().getContentAsString()).isEqualTo(201);
        JsonNode corps = objectMapper.readTree(reponse.getResponse().getContentAsString());
        assertThat(corps.get("montantImpute").asText()).isEqualTo("50000.00");
        assertThat(corps.get("montantAvance").asText()).isEqualTo("0.00");

        Map<String, Object> affectation = jdbc.queryForMap("""
                SELECT vente_id, solde_initial_id, montant FROM affectation_paiement WHERE paiement_id = ?
                """, paiement);
        assertThat(affectation.get("vente_id")).isNull();
        assertThat((UUID) affectation.get("solde_initial_id")).isEqualTo(solde);
        assertThat((BigDecimal) affectation.get("montant")).isEqualByComparingTo("50000");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM vente", Integer.class)).isEqualTo(ventesAvant);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM facture", Integer.class)).isEqualTo(facturesAvant);
    }
}
