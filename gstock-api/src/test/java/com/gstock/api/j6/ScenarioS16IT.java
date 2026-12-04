package com.gstock.api.j6;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.gstock.api.IntegrationTestBase;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

/** S-16 : aucun remboursement sans crédit client disponible (RG-RET-009, RG-PAI-011). */
class ScenarioS16IT extends IntegrationTestBase {

    @Test
    void un_remboursement_sans_credit_disponible_est_refuse() throws Exception {
        String jeton = connexion();
        UUID client = JeuDonneesJ6.creerClient(jdbc, "500000");
        UUID remboursement = JeuDonneesJ6.nouvelId();

        var reponse = mockMvc.perform(post("/api/v1/refunds")
                        .header("Authorization", "Bearer " + jeton)
                        .header("Idempotency-Key", "j6-s16-rem-" + remboursement)
                        .contentType(APPLICATION_JSON)
                        .content(JeuDonneesJ6.corps(objectMapper, Map.of(
                                "id", remboursement.toString(),
                                "clientId", client.toString(),
                                "montant", "50000",
                                "modePaiementCode", "ESPECES",
                                "motif", "Remboursement sans credit"))))
                .andReturn();
        assertThat(reponse.getResponse().getStatus()).isEqualTo(422);
        JsonNode erreur = objectMapper.readTree(reponse.getResponse().getContentAsString());
        assertThat(erreur.get("code").asText()).isEqualTo("CREDIT_CLIENT_INSUFFISANT");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM remboursement_client WHERE id = ?",
                Integer.class, remboursement)).isZero();
    }
}
