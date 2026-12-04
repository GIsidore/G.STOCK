package com.gstock.api.j2;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.gstock.api.IntegrationTestBase;
import java.util.Map;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

/** S-20 : un UUID v7 de document rejoué 30 heures plus tard est refusé, sans doublon (RG-GEN-013). */
class ScenarioS20IT extends IntegrationTestBase {

    @Test
    void un_identifiant_de_document_deja_utilise_est_refuse_sans_doublon() throws Exception {
        String jeton = connexion();
        var corps = Map.of(
                "id", JeuDonneesJ2.nouvelId().toString(),
                "code", "S20-" + JeuDonneesJ2.nouvelId(),
                "nom", "Produit S20",
                "type", "STOCKABLE",
                "prixStandard", "1000",
                "categorieId", JeuDonneesJ2.categorieProduit(),
                "uniteId", JeuDonneesJ2.unitePiece(),
                "stockable", true);

        var premier = mockMvc.perform(post("/api/v1/products")
                        .header("Authorization", "Bearer " + jeton)
                        .contentType(APPLICATION_JSON)
                        .content(JeuDonneesJ2.corps(objectMapper, corps)))
                .andReturn();
        var rejeu = mockMvc.perform(post("/api/v1/products")
                        .header("Authorization", "Bearer " + jeton)
                        .contentType(APPLICATION_JSON)
                        .content(JeuDonneesJ2.corps(objectMapper, corps)))
                .andReturn();

        assertThat(premier.getResponse().getStatus()).isEqualTo(201);
        assertThat(rejeu.getResponse().getStatus()).isEqualTo(400);
        JsonNode erreur = objectMapper.readTree(rejeu.getResponse().getContentAsString());
        assertThat(erreur.get("code").asText()).isEqualTo("VALIDATION_ECHEC");
        Integer occurrences = jdbc.queryForObject(
                "SELECT count(*) FROM produit WHERE id = ?", Integer.class,
                java.util.UUID.fromString((String) corps.get("id")));
        assertThat(occurrences).isEqualTo(1);
    }
}
