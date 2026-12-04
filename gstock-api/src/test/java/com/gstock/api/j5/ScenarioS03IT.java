package com.gstock.api.j5;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.gstock.api.IntegrationTestBase;
import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

/** S-03 : acompte minimum atteint, échéancier posé, livraison autorisée et exposition calculée. */
class ScenarioS03IT extends IntegrationTestBase {

    @Test
    void la_livraison_est_autorisee_et_l_exposition_reste_a_280000() throws Exception {
        String jeton = connexion();
        UUID auteur = JeuDonneesJ5.administrateur(jdbc);
        UUID depot = JeuDonneesJ5.depotPrincipal(jdbc);
        UUID client = JeuDonneesJ5.creerClient(jdbc, "500000");
        UUID produit = JeuDonneesJ5.creerProduit(jdbc, "100000");
        JeuDonneesJ5.creerStock(jdbc, produit, depot, "4", "80000", auteur);
        UUID vente = JeuDonneesJ5.creerVente(jdbc, client, produit, depot, "4", "400000", "CREDIT");
        JeuDonneesJ5.creerEcheancier(jdbc, vente, "400000");
        JeuDonneesJ5.ouvrirSessionCaisse(jdbc, auteur, "0");
        JeuDonneesJ5.fixerAcompteMinimum(jdbc, "30");

        assertThat(mockMvc.perform(post("/api/v1/sales/" + vente + "/validate")
                        .header("Authorization", "Bearer " + jeton)
                        .header("Idempotency-Key", "j5-s03-val-" + vente)
                        .contentType(APPLICATION_JSON).content("{}"))
                .andReturn().getResponse().getStatus()).isEqualTo(200);

        UUID paiement = JeuDonneesJ5.nouvelId();
        var encaissement = mockMvc.perform(post("/api/v1/payments")
                        .header("Authorization", "Bearer " + jeton)
                        .header("Idempotency-Key", "j5-s03-pai-" + paiement)
                        .contentType(APPLICATION_JSON)
                        .content(JeuDonneesJ5.corps(objectMapper, Map.of(
                                "id", paiement.toString(),
                                "clientId", client.toString(),
                                "modePaiementCode", "VIREMENT",
                                "montantRecu", "120000",
                                "venteId", vente.toString(),
                                "reference", "VIR-S03-" + paiement))))
                .andReturn();
        assertThat(encaissement.getResponse().getStatus())
                .as(encaissement.getResponse().getContentAsString()).isEqualTo(201);

        UUID livraison = JeuDonneesJ5.nouvelId();
        var resultat = mockMvc.perform(post("/api/v1/deliveries")
                        .header("Authorization", "Bearer " + jeton)
                        .header("Idempotency-Key", "j5-s03-liv-" + livraison)
                        .contentType(APPLICATION_JSON)
                        .content(JeuDonneesJ5.corps(objectMapper, Map.of(
                                "id", livraison.toString(),
                                "venteId", vente.toString(),
                                "lignes", Map.of(JeuDonneesJ5.ligneVente(jdbc, vente).toString(), "4")))))
                .andReturn();
        assertThat(resultat.getResponse().getStatus())
                .as(resultat.getResponse().getContentAsString()).isEqualTo(201);

        Integer mouvements = jdbc.queryForObject("""
                SELECT count(*) FROM mouvement_stock WHERE type = 'SORTIE_LIVRAISON' AND id_source = ?
                """, Integer.class, livraison);
        assertThat(mouvements).isEqualTo(1);
        BigDecimal physique = jdbc.queryForObject("""
                SELECT quantite_physique FROM stock_depot WHERE produit_id = ?
                """, BigDecimal.class, produit);
        assertThat(physique).isEqualByComparingTo("0");
        Integer reservation = jdbc.queryForObject("""
                SELECT count(*) FROM reservation r JOIN ligne_vente lv ON lv.id = r.ligne_vente_id
                WHERE lv.vente_id = ? AND r.statut = 'CONSOMMEE'
                """, Integer.class, vente);
        assertThat(reservation).isEqualTo(1);

        var exposition = mockMvc.perform(get("/api/v1/clients/" + client + "/exposition")
                        .header("Authorization", "Bearer " + jeton))
                .andReturn();
        assertThat(exposition.getResponse().getStatus())
                .as(exposition.getResponse().getContentAsString()).isEqualTo(200);
        JsonNode corps = objectMapper.readTree(exposition.getResponse().getContentAsString());
        assertThat(corps.get("exposition").asText()).isEqualTo("280000.00");
        assertThat(corps.get("avances").asText()).isEqualTo("0.00");
    }
}
