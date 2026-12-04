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

/** S-15 : la réduction de créance absorbe l'impayé, le reste devient crédit remboursable (RG-RET-004). */
class ScenarioS15IT extends IntegrationTestBase {

    @Test
    void un_retour_de_80000_sur_une_vente_payee_40000_laisse_un_credit_de_20000() throws Exception {
        String jeton = connexion();
        UUID auteur = JeuDonneesJ6.administrateur(jdbc);
        UUID depot = JeuDonneesJ6.depotPrincipal(jdbc);
        UUID caisse = JeuDonneesJ6.creerCaisse(jdbc);
        UUID session = JeuDonneesJ6.ouvrirSession(jdbc, caisse, auteur, "0");
        UUID client = JeuDonneesJ6.creerClient(jdbc, "500000");
        UUID produit = JeuDonneesJ6.creerProduit(jdbc, "10000");
        JeuDonneesJ6.creerStock(jdbc, produit, depot, "10", "6000", auteur);
        UUID vente = JeuDonneesJ6.creerVenteAvecLignes(jdbc, client, "CREDIT", "100000",
                List.of(new JeuDonneesJ6.Ligne(produit, depot, "10", "100000")));
        UUID ligne = JeuDonneesJ6.ligneVente(jdbc, vente, produit);

        assertThat(mockMvc.perform(post("/api/v1/sales/" + vente + "/validate")
                        .header("Authorization", "Bearer " + jeton)
                        .header("Idempotency-Key", "j6-s15-val-" + vente)
                        .contentType(APPLICATION_JSON).content("{}"))
                .andReturn().getResponse().getStatus()).isEqualTo(200);
        JeuDonneesJ6.marquerLivree(jdbc, ligne, "10");
        JeuDonneesJ6.payerVente(jdbc, vente, client, "ESPECES", "40000", session, auteur);

        UUID retour = JeuDonneesJ6.nouvelId();
        var reponseRetour = mockMvc.perform(post("/api/v1/returns")
                        .header("Authorization", "Bearer " + jeton)
                        .header("Idempotency-Key", "j6-s15-ret-" + retour)
                        .contentType(APPLICATION_JSON)
                        .content(JeuDonneesJ6.corps(objectMapper, Map.of(
                                "id", retour.toString(),
                                "venteId", vente.toString(),
                                "lignes", Map.of(ligne.toString(), "8"),
                                "decision", "REMISE_EN_VENTE",
                                "motif", "Retour partiel accepte"))))
                .andReturn();
        assertThat(reponseRetour.getResponse().getStatus())
                .as(reponseRetour.getResponse().getContentAsString()).isEqualTo(201);
        JsonNode corps = objectMapper.readTree(reponseRetour.getResponse().getContentAsString());
        assertThat(corps.get("valeur").asText()).isEqualTo("80000.00");
        assertThat(corps.get("reductionCreance").asText()).isEqualTo("60000.00");
        assertThat(corps.get("creditMontant").asText()).isEqualTo("20000.00");

        BigDecimal reduction = jdbc.queryForObject("""
                SELECT COALESCE(SUM(montant), 0) FROM ajustement_creance
                WHERE vente_id = ? AND retour_client_id = ?
                """, BigDecimal.class, vente, retour);
        assertThat(reduction).isEqualByComparingTo("60000");
        UUID credit = jdbc.queryForObject("""
                SELECT id FROM credit_client WHERE client_id = ? AND type = 'AVOIR_RETOUR'
                """, UUID.class, client);
        assertThat(jdbc.queryForObject("SELECT montant_initial FROM credit_client WHERE id = ?",
                BigDecimal.class, credit)).isEqualByComparingTo("20000");

        UUID remboursement = JeuDonneesJ6.nouvelId();
        var reponseRemboursement = mockMvc.perform(post("/api/v1/refunds")
                        .header("Authorization", "Bearer " + jeton)
                        .header("Idempotency-Key", "j6-s15-rem-" + remboursement)
                        .contentType(APPLICATION_JSON)
                        .content(JeuDonneesJ6.corps(objectMapper, Map.of(
                                "id", remboursement.toString(),
                                "clientId", client.toString(),
                                "creditId", credit.toString(),
                                "montant", "20000",
                                "modePaiementCode", "ESPECES",
                                "motif", "Remboursement du solde du retour",
                                "sessionCaisseId", session.toString()))))
                .andReturn();
        assertThat(reponseRemboursement.getResponse().getStatus())
                .as(reponseRemboursement.getResponse().getContentAsString()).isEqualTo(201);
        assertThat(jdbc.queryForObject("SELECT statut FROM remboursement_client WHERE id = ?",
                String.class, remboursement)).isEqualTo("REALISE");
        assertThat(jdbc.queryForObject("SELECT montant_restant FROM credit_client WHERE id = ?",
                BigDecimal.class, credit)).isEqualByComparingTo("0");
        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM operation_caisse
                WHERE remboursement_client_id = ? AND session_caisse_id = ?
                """, Integer.class, remboursement, session)).isEqualTo(1);
    }
}
