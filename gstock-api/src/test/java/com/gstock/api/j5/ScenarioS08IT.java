package com.gstock.api.j5;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.gstock.api.IntegrationTestBase;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;

/** S-08 : une référence mobile money déjà utilisée est refusée (RG-PAI-010). */
class ScenarioS08IT extends IntegrationTestBase {

    @Test
    void une_reference_deja_utilisee_est_refusee_sans_second_paiement() throws Exception {
        String jeton = connexion();
        UUID auteur = JeuDonneesJ5.administrateur(jdbc);
        UUID client = JeuDonneesJ5.creerClient(jdbc, "500000");
        UUID solde = JeuDonneesJ5.creerSoldeInitial(jdbc, client, "100000");
        UUID premier = JeuDonneesJ5.nouvelId();
        var premiere = paiement(jeton, premier, client, solde, "  mtn 123 ab ");
        assertThat(premiere.getResponse().getStatus())
                .as(premiere.getResponse().getContentAsString()).isEqualTo(201);

        var doublon = paiement(jeton, JeuDonneesJ5.nouvelId(), client, solde, "MTN123AB");
        assertThat(doublon.getResponse().getStatus()).isEqualTo(409);
        JsonNode erreur = objectMapper.readTree(doublon.getResponse().getContentAsString());
        assertThat(erreur.get("code").asText()).isEqualTo("REFERENCE_PAIEMENT_DUPLIQUEE");

        Integer paiements = jdbc.queryForObject(
                "SELECT count(*) FROM paiement_client WHERE mode_paiement_code = 'MOBILE_MONEY'",
                Integer.class);
        assertThat(paiements).isEqualTo(1);
        String reference = jdbc.queryForObject(
                "SELECT reference_normalisee FROM paiement_client WHERE id = ?", String.class, premier);
        assertThat(reference).isEqualTo("MTN123AB");
    }

    private MvcResult paiement(String jeton, UUID id, UUID client, UUID solde, String reference) throws Exception {
        return mockMvc.perform(post("/api/v1/payments")
                        .header("Authorization", "Bearer " + jeton)
                        .header("Idempotency-Key", "j5-s08-" + id)
                        .contentType(APPLICATION_JSON)
                        .content(JeuDonneesJ5.corps(objectMapper, Map.of(
                                "id", id.toString(),
                                "clientId", client.toString(),
                                "modePaiementCode", "MOBILE_MONEY",
                                "montantRecu", "50000",
                                "soldeInitialId", solde.toString(),
                                "operateur", "MTN",
                                "reference", reference,
                                "numeroPayeur", "+22670123456"))))
                .andReturn();
    }
}
