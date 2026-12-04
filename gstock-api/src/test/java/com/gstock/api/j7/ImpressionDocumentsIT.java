package com.gstock.api.j7;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.gstock.api.IntegrationTestBase;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

/** RG-FAC-004 : les autres documents portent la mention non fiscale et journalisent les tirages. */
class ImpressionDocumentsIT extends IntegrationTestBase {

    @Test
    void le_second_tirage_d_un_bon_de_livraison_et_d_un_retour_est_un_duplicata() throws Exception {
        String jeton = connexion();
        UUID depot = JeuDonneesJ7.depotPrincipal(jdbc);
        UUID client = JeuDonneesJ7.creerClient(jdbc, "500000");
        UUID produit = JeuDonneesJ7.creerProduit(jdbc, "10000");
        JeuDonneesJ7.creerStock(jdbc, produit, depot, "5", "6000", JeuDonneesJ7.administrateur(jdbc));
        UUID vente = JeuDonneesJ7.creerVenteBrouillon(jdbc, client, "10000");
        JeuDonneesJ7.ajouterLigne(jdbc, vente, produit, depot, "1", "10000");
        var validation = mockMvc.perform(post("/api/v1/sales/" + vente + "/validate")
                        .header("Authorization", "Bearer " + jeton)
                        .header("Idempotency-Key", "j7-impression-val-" + vente)
                        .contentType(APPLICATION_JSON).content("{}"))
                .andReturn();
        assertThat(validation.getResponse().getStatus()).isEqualTo(200);

        String numeroLivraison = "J7BL-" + JeuDonneesJ7.nouvelId().toString().substring(24);
        String numeroRetour = "J7RET-" + JeuDonneesJ7.nouvelId().toString().substring(24);
        UUID livraison = JeuDonneesJ7.insererLivraison(jdbc, vente, numeroLivraison);
        UUID retour = JeuDonneesJ7.insererRetour(jdbc, vente, numeroRetour);

        verifierPremierEtDuplicata(jeton, "/api/v1/deliveries/" + numeroLivraison + "/print",
                numeroLivraison, livraison);
        verifierPremierEtDuplicata(jeton, "/api/v1/returns/" + numeroRetour + "/print",
                numeroRetour, retour);
    }

    private void verifierPremierEtDuplicata(String jeton, String url, String numero, UUID id)
            throws Exception {
        var premier = mockMvc.perform(get(url).header("Authorization", "Bearer " + jeton)).andReturn();
        assertThat(premier.getResponse().getStatus())
                .as(premier.getResponse().getContentAsString()).isEqualTo(200);
        JsonNode corps = objectMapper.readTree(premier.getResponse().getContentAsString());
        assertThat(corps.get("numero").asText()).isEqualTo(numero);
        assertThat(corps.get("mention").asText()).isEqualTo("Document de gestion, non fiscal");
        assertThat(corps.get("duplicata").asBoolean()).isFalse();

        var second = mockMvc.perform(get(url).header("Authorization", "Bearer " + jeton)).andReturn();
        assertThat(second.getResponse().getStatus()).isEqualTo(200);
        assertThat(objectMapper.readTree(second.getResponse().getContentAsString())
                .get("duplicata").asBoolean()).isTrue();

        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM journal_audit
                WHERE action = 'IMPRESSION_DOCUMENT' AND id_objet = ?
                """, Integer.class, id)).isEqualTo(2);
    }
}
