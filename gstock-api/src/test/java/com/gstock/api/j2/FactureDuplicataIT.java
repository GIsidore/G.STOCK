package com.gstock.api.j2;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.gstock.api.IntegrationTestBase;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;

/**
 * S-22 : le premier tirage d'une facture est l'original, le suivant porte DUPLICATA et est
 * journalisé (RG-FAC-004). La mention « Document de gestion, non fiscal » est toujours présente.
 */
class FactureDuplicataIT extends IntegrationTestBase {

    @Test
    void un_duplicata_est_journalise_et_la_mention_non_fiscal_est_toujours_presente() throws Exception {
        String jeton = connexion();
        UUID auteur = JeuDonneesJ2.administrateur(jdbc);
        String depot = JeuDonneesJ2.depotPrincipal(jdbc);
        UUID produit = JeuDonneesJ2.creerProduit(
                jdbc, "J4-DUP-" + JeuDonneesJ2.nouvelId(), "STOCKABLE", "150000.00");
        JeuDonneesJ2.creerStock(jdbc, produit, UUID.fromString(depot), "3", "100000.0000", auteur);
        UUID vente = JeuDonneesJ2.creerVente(jdbc, produit, UUID.fromString(depot), "1");

        MvcResult validation = mockMvc.perform(post("/api/v1/sales/" + vente + "/validate")
                        .header("Authorization", "Bearer " + jeton)
                        .header("Idempotency-Key", "j4-dup-val-" + vente)
                        .header("X-Correlation-Id", "j4-dup-val-" + vente)
                        .contentType(APPLICATION_JSON)
                        .content("{}"))
                .andReturn();
        assertThat(validation.getResponse().getStatus()).as("validation de vente").isEqualTo(200);
        JsonNode validee = objectMapper.readTree(validation.getResponse().getContentAsString());
        String numeroFacture = validee.get("factureNumero").asText();
        assertThat(numeroFacture).startsWith("FAC-");

        MvcResult premier = imprimer(jeton, numeroFacture, "j4-dup-premier-" + vente);
        assertThat(premier.getResponse().getStatus()).isEqualTo(200);
        JsonNode original = objectMapper.readTree(premier.getResponse().getContentAsString());
        assertThat(original.get("mention").asText()).isEqualTo("Document de gestion, non fiscal");
        assertThat(original.get("duplicata").asBoolean()).isFalse();

        MvcResult second = imprimer(jeton, numeroFacture, "j4-dup-second-" + vente);
        assertThat(second.getResponse().getStatus()).isEqualTo(200);
        JsonNode copie = objectMapper.readTree(second.getResponse().getContentAsString());
        assertThat(copie.get("mention").asText()).isEqualTo("Document de gestion, non fiscal");
        assertThat(copie.get("duplicata").asBoolean()).isTrue();

        Integer tirages = jdbc.queryForObject(
                "SELECT count(*) FROM journal_audit WHERE action = 'IMPRESSION_FACTURE' AND id_objet = ?",
                Integer.class, uuidFacture(numeroFacture));
        assertThat(tirages).as("chaque tirage est journalisé").isEqualTo(2);
    }

    private UUID uuidFacture(String numero) {
        return jdbc.queryForObject("SELECT id FROM facture WHERE numero = ?", UUID.class, numero);
    }

    private MvcResult imprimer(String jeton, String numero, String correlation) throws Exception {
        return mockMvc.perform(get("/api/v1/invoices/" + numero + "/print")
                        .header("Authorization", "Bearer " + jeton)
                        .header("X-Correlation-Id", correlation))
                .andReturn();
    }
}
