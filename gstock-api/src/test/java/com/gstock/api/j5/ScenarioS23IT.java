package com.gstock.api.j5;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.gstock.api.IntegrationTestBase;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

/** S-23 : le retour réduit d'abord la dernière tranche ; l'échéancier est calculé, jamais stocké. */
class ScenarioS23IT extends IntegrationTestBase {

    @Test
    void la_reduction_est_imputee_a_la_derniere_tranche_et_le_statut_est_calcule() throws Exception {
        String jeton = connexion();
        UUID auteur = JeuDonneesJ5.administrateur(jdbc);
        UUID depot = JeuDonneesJ5.depotPrincipal(jdbc);
        UUID client = JeuDonneesJ5.creerClient(jdbc, "500000");
        UUID produit = JeuDonneesJ5.creerProduit(jdbc, "100000");
        JeuDonneesJ5.creerStock(jdbc, produit, depot, "4", "80000", auteur);
        UUID vente = JeuDonneesJ5.creerVente(jdbc, client, produit, depot, "4", "400000", "CREDIT");
        JeuDonneesJ5.creerEcheancier(jdbc, vente, "400000");
        JeuDonneesJ5.ouvrirSessionCaisse(jdbc, auteur, "0");

        UUID paiement = JeuDonneesJ5.nouvelId();
        var encaissement = mockMvc.perform(post("/api/v1/payments")
                        .header("Authorization", "Bearer " + jeton)
                        .header("Idempotency-Key", "j5-s23-pai-" + paiement)
                        .contentType(APPLICATION_JSON)
                        .content(JeuDonneesJ5.corps(objectMapper, Map.of(
                                "id", paiement.toString(),
                                "clientId", client.toString(),
                                "modePaiementCode", "VIREMENT",
                                "montantRecu", "250000",
                                "venteId", vente.toString(),
                                "reference", "VIR-S23-" + paiement))))
                .andReturn();
        assertThat(encaissement.getResponse().getStatus())
                .as(encaissement.getResponse().getContentAsString()).isEqualTo(201);

        JeuDonneesJ5.reduireCreanceParRetour(jdbc, vente, auteur, "100000");

        var reponse = mockMvc.perform(get("/api/v1/sales/" + vente + "/installments")
                        .header("Authorization", "Bearer " + jeton))
                .andReturn();
        assertThat(reponse.getResponse().getStatus())
                .as(reponse.getResponse().getContentAsString()).isEqualTo(200);
        JsonNode tranches = objectMapper.readTree(reponse.getResponse().getContentAsString());
        assertThat(tranches.size()).isEqualTo(2);
        JsonNode premiere = tranches.get(0);
        JsonNode deuxieme = tranches.get(1);
        assertThat(premiere.get("montantPaye").asText()).isEqualTo("200000.00");
        assertThat(premiere.get("statut").asText()).isEqualTo("PAYEE");
        assertThat(deuxieme.get("montantAjuste").asText()).isEqualTo("100000.00");
        assertThat(deuxieme.get("statut").asText()).isEqualTo("PARTIELLEMENT_PAYEE");
        assertThat(deuxieme.get("montantPaye").asText()).isEqualTo("50000.00");
        assertThat(deuxieme.get("restant").asText()).isEqualTo("50000.00");
    }
}
