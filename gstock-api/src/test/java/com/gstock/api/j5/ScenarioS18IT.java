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

/** S-18 : le caissier qui a saisi un paiement mobile ne peut pas le vérifier (RG-PAI-014). */
class ScenarioS18IT extends IntegrationTestBase {

    @Test
    void le_saisisseur_ne_peut_pas_verifier_son_propre_paiement() throws Exception {
        String jeton = connexion();
        UUID caissier = JeuDonneesJ5.creerUtilisateurAvecRole(jdbc, "CAISSIER");
        UUID verificateur = JeuDonneesJ5.creerUtilisateurAvecRole(jdbc, "CAISSIER");
        UUID client = JeuDonneesJ5.creerClient(jdbc, "500000");
        UUID solde = JeuDonneesJ5.creerSoldeInitial(jdbc, client, "100000");
        UUID paiement = JeuDonneesJ5.nouvelId();

        var saisie = mockMvc.perform(post("/api/v1/payments")
                        .header("Authorization", "Bearer " + jeton)
                        .header("X-Correlation-Id", "j5-s18-saisie")
                        .header("Idempotency-Key", "j5-s18-" + paiement)
                        .contentType(APPLICATION_JSON)
                        .content(JeuDonneesJ5.corps(objectMapper, Map.of(
                                "id", paiement.toString(),
                                "clientId", client.toString(),
                                "modePaiementCode", "MOBILE_MONEY",
                                "montantRecu", "50000",
                                "soldeInitialId", solde.toString(),
                                "operateur", "MTN",
                                "reference", "S18-" + paiement,
                                "numeroPayeur", "+22670123456",
                                "saisiPar", caissier.toString()))))
                .andReturn();
        assertThat(saisie.getResponse().getStatus()).as(saisie.getResponse().getContentAsString()).isEqualTo(201);
        String statut = jdbc.queryForObject(
                "SELECT statut_verification FROM paiement_client WHERE id = ?", String.class, paiement);
        assertThat(statut).isEqualTo("DECLARE");

        var refus = verifier(jeton, paiement, caissier);
        assertThat(refus.getResponse().getStatus()).isEqualTo(403);
        JsonNode erreur = objectMapper.readTree(refus.getResponse().getContentAsString());
        assertThat(erreur.get("code").asText()).isEqualTo("VERIFICATEUR_IDENTIQUE");

        var acceptation = verifier(jeton, paiement, verificateur);
        assertThat(acceptation.getResponse().getStatus())
                .as(acceptation.getResponse().getContentAsString()).isEqualTo(200);
        statut = jdbc.queryForObject(
                "SELECT statut_verification FROM paiement_client WHERE id = ?", String.class, paiement);
        assertThat(statut).isEqualTo("VERIFIE");
    }

    private MvcResult verifier(String jeton, UUID paiement, UUID verificateur) throws Exception {
        return mockMvc.perform(post("/api/v1/payments/" + paiement + "/verify")
                        .header("Authorization", "Bearer " + jeton)
                        .header("Idempotency-Key", "j5-s18-verify-" + verificateur)
                        .contentType(APPLICATION_JSON)
                        .content(JeuDonneesJ5.corps(objectMapper,
                                Map.of("verificateurId", verificateur.toString()))))
                .andReturn();
    }
}
