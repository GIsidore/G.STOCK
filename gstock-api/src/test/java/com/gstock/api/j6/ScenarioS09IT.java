package com.gstock.api.j6;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.gstock.api.IntegrationTestBase;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

/** S-09 : la remise globale répartie est respectée et chaque retour déduit les précédents (RG-RET-002). */
class ScenarioS09IT extends IntegrationTestBase {

    @Test
    void le_second_retour_ne_rend_pas_deux_fois_la_meme_valeur() throws Exception {
        String jeton = connexion();
        UUID auteur = JeuDonneesJ6.administrateur(jdbc);
        UUID depot = JeuDonneesJ6.depotPrincipal(jdbc);
        UUID caisse = JeuDonneesJ6.creerCaisse(jdbc);
        UUID session = JeuDonneesJ6.ouvrirSession(jdbc, caisse, auteur, "0");
        UUID client = JeuDonneesJ6.creerClient(jdbc, "500000");
        UUID produit = JeuDonneesJ6.creerProduit(jdbc, "35000");
        JeuDonneesJ6.creerStock(jdbc, produit, depot, "3", "20000", auteur);
        UUID vente = JeuDonneesJ6.creerVenteAvecLignes(jdbc, client, "COMPTANT", "90000",
                List.of(new JeuDonneesJ6.Ligne(produit, depot, "3", "90000")));
        UUID ligne = JeuDonneesJ6.ligneVente(jdbc, vente, produit);
        jdbc.update("UPDATE ligne_vente SET prix_initial = 35000, remise_appliquee = 5000 WHERE id = ?", ligne);
        jdbc.update("UPDATE vente SET remise_globale = 15000 WHERE id = ?", vente);

        assertThat(mockMvc.perform(post("/api/v1/sales/" + vente + "/validate")
                        .header("Authorization", "Bearer " + jeton)
                        .header("Idempotency-Key", "j6-s09-val-" + vente)
                        .contentType(APPLICATION_JSON).content("{}"))
                .andReturn().getResponse().getStatus()).isEqualTo(200);
        JeuDonneesJ6.marquerLivree(jdbc, ligne, "3");
        JeuDonneesJ6.payerVente(jdbc, vente, client, "ESPECES", "90000", session, auteur);

        BigDecimal premiereValeur = retourner(jeton, vente, ligne, "1", "j6-s09-r1-" + ligne);
        BigDecimal secondeValeur = retourner(jeton, vente, ligne, "1", "j6-s09-r2-" + ligne);

        assertThat(premiereValeur).isEqualByComparingTo("30000");
        assertThat(secondeValeur).isEqualByComparingTo("30000");
        BigDecimal totalCredite = jdbc.queryForObject("""
                SELECT COALESCE(SUM(montant_initial), 0) FROM credit_client
                WHERE client_id = ? AND type = 'AVOIR_RETOUR'
                """, BigDecimal.class, client);
        assertThat(totalCredite).isEqualByComparingTo("60000");
        assertThat(jdbc.queryForObject("""
                SELECT COALESCE(SUM(quantite), 0) FROM ligne_retour_client lrc
                JOIN retour_client rc ON rc.id = lrc.retour_client_id
                WHERE rc.vente_id = ?
                """, BigDecimal.class, vente)).isEqualByComparingTo("2");
    }

    private BigDecimal retourner(String jeton, UUID vente, UUID ligne, String quantite, String cle)
            throws Exception {
        UUID retour = JeuDonneesJ6.nouvelId();
        var reponse = mockMvc.perform(post("/api/v1/returns")
                        .header("Authorization", "Bearer " + jeton)
                        .header("Idempotency-Key", cle)
                        .contentType(APPLICATION_JSON)
                        .content(JeuDonneesJ6.corps(objectMapper, Map.of(
                                "id", retour.toString(),
                                "venteId", vente.toString(),
                                "lignes", Map.of(ligne.toString(), quantite),
                                "decision", "REMISE_EN_VENTE",
                                "motif", "Retour controle J6"))))
                .andReturn();
        assertThat(reponse.getResponse().getStatus())
                .as(reponse.getResponse().getContentAsString()).isEqualTo(201);
        JsonNode corps = objectMapper.readTree(reponse.getResponse().getContentAsString());
        return new BigDecimal(corps.get("valeur").asText());
    }
}
