package com.gstock.api.j6;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.gstock.api.IntegrationTestBase;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

/** S-21 : le retour crée un avoir AVR lié à la facture, qui reste inchangée (RG-FAC-003). */
class ScenarioS21IT extends IntegrationTestBase {

    @Test
    void un_retour_accepte_cree_un_avoir_sans_modifier_la_facture() throws Exception {
        String jeton = connexion();
        UUID auteur = JeuDonneesJ6.administrateur(jdbc);
        UUID depot = JeuDonneesJ6.depotPrincipal(jdbc);
        UUID client = JeuDonneesJ6.creerClient(jdbc, "500000");
        UUID productRetour = JeuDonneesJ6.creerProduit(jdbc, "30000");
        UUID productAutre = JeuDonneesJ6.creerProduit(jdbc, "70000");
        JeuDonneesJ6.creerStock(jdbc, productRetour, depot, "1", "20000", auteur);
        JeuDonneesJ6.creerStock(jdbc, productAutre, depot, "1", "50000", auteur);
        UUID vente = JeuDonneesJ6.creerVenteAvecLignes(jdbc, client, "COMPTANT", "100000",
                java.util.List.of(new JeuDonneesJ6.Ligne(productRetour, depot, "1", "30000"),
                        new JeuDonneesJ6.Ligne(productAutre, depot, "1", "70000")));
        UUID ligneRetour = JeuDonneesJ6.ligneVente(jdbc, vente, productRetour);

        assertThat(mockMvc.perform(post("/api/v1/sales/" + vente + "/validate")
                        .header("Authorization", "Bearer " + jeton)
                        .header("Idempotency-Key", "j6-s21-val-" + vente)
                        .contentType(APPLICATION_JSON).content("{}"))
                .andReturn().getResponse().getStatus()).isEqualTo(200);
        JeuDonneesJ6.marquerLivree(jdbc, ligneRetour, "1");

        UUID factureId = jdbc.queryForObject("""
                SELECT id FROM facture WHERE vente_id = ? AND type = 'FACTURE'
                """, UUID.class, vente);
        Map<String, Object> factureAvant = jdbc.queryForMap("SELECT * FROM facture WHERE id = ?", factureId);

        UUID retour = JeuDonneesJ6.nouvelId();
        var reponse = mockMvc.perform(post("/api/v1/returns")
                        .header("Authorization", "Bearer " + jeton)
                        .header("Idempotency-Key", "j6-s21-ret-" + retour)
                        .contentType(APPLICATION_JSON)
                        .content(JeuDonneesJ6.corps(objectMapper, Map.of(
                                "id", retour.toString(),
                                "venteId", vente.toString(),
                                "lignes", Map.of(ligneRetour.toString(), "1"),
                                "decision", "REMISE_EN_VENTE",
                                "motif", "Retour accepte apres controle"))))
                .andReturn();
        assertThat(reponse.getResponse().getStatus())
                .as(reponse.getResponse().getContentAsString()).isEqualTo(201);
        JsonNode corps = objectMapper.readTree(reponse.getResponse().getContentAsString());
        assertThat(corps.get("valeur").asText()).isEqualTo("30000.00");
        assertThat(corps.get("avoirNumero").asText()).startsWith("AVR-");

        Map<String, Object> factureApres = jdbc.queryForMap("SELECT * FROM facture WHERE id = ?", factureId);
        assertThat(factureApres).isEqualTo(factureAvant);

        Map<String, Object> avoir = jdbc.queryForMap("""
                SELECT id, numero, type, total, facture_origine_id FROM facture
                WHERE facture_origine_id = ? AND type = 'AVOIR'
                """, factureId);
        assertThat(avoir.get("numero").toString()).startsWith("AVR-");
        assertThat((java.math.BigDecimal) avoir.get("total")).isEqualByComparingTo("30000");
        assertThat((UUID) avoir.get("facture_origine_id")).isEqualTo(factureId);
        assertThat((UUID) jdbc.queryForObject(
                "SELECT avoir_id FROM retour_client WHERE id = ?", UUID.class, retour))
                .isEqualTo(avoir.get("id"));
        assertThat(jdbc.queryForObject(
                "SELECT count(*) FROM facture WHERE vente_id = ? AND type = 'FACTURE'",
                Integer.class, vente)).isEqualTo(1);
    }
}
