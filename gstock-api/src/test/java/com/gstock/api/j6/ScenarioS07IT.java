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

/** S-07 : annuler après clôture ne réécrit pas la session et rembourse dans la suivante (RG-VTE-012). */
class ScenarioS07IT extends IntegrationTestBase {

    @Test
    void le_remboursement_est_impute_a_la_session_ouverte_suivante() throws Exception {
        String jeton = connexion();
        UUID auteur = JeuDonneesJ6.administrateur(jdbc);
        UUID approbateur = JeuDonneesJ6.creerUtilisateurAvecRole(jdbc, "RESPONSABLE");
        UUID depot = JeuDonneesJ6.depotPrincipal(jdbc);
        UUID caisse = JeuDonneesJ6.creerCaisse(jdbc);
        UUID premiereSession = JeuDonneesJ6.ouvrirSession(jdbc, caisse, auteur, "0");
        UUID client = JeuDonneesJ6.creerClient(jdbc, "500000");
        UUID produit = JeuDonneesJ6.creerProduit(jdbc, "40000");
        JeuDonneesJ6.creerStock(jdbc, produit, depot, "1", "25000", auteur);
        UUID vente = JeuDonneesJ6.creerVenteAvecLignes(jdbc, client, "COMPTANT", "40000",
                List.of(new JeuDonneesJ6.Ligne(produit, depot, "1", "40000")));

        assertThat(mockMvc.perform(post("/api/v1/sales/" + vente + "/validate")
                        .header("Authorization", "Bearer " + jeton)
                        .header("Idempotency-Key", "j6-s07-val-" + vente)
                        .contentType(APPLICATION_JSON).content("{}"))
                .andReturn().getResponse().getStatus()).isEqualTo(200);
        JeuDonneesJ6.payerVente(jdbc, vente, client, "ESPECES", "40000", premiereSession, auteur);
        UUID ligne = JeuDonneesJ6.ligneVente(jdbc, vente, produit);
        UUID reservation = jdbc.queryForObject("SELECT id FROM reservation WHERE ligne_vente_id = ?",
                UUID.class, ligne);
        JeuDonneesJ6.cloreSession(jdbc, premiereSession, "40000");
        Map<String, Object> clatureAvant = jdbc.queryForMap(
                "SELECT * FROM session_caisse WHERE id = ?", premiereSession);
        UUID secondeSession = JeuDonneesJ6.ouvrirSession(jdbc, caisse, auteur, "40000");

        var reponse = mockMvc.perform(post("/api/v1/sales/" + vente + "/cancel")
                        .header("Authorization", "Bearer " + jeton)
                        .header("Idempotency-Key", "j6-s07-ann-" + vente)
                        .contentType(APPLICATION_JSON)
                        .content(JeuDonneesJ6.corps(objectMapper, Map.of(
                                "motif", "Annulation apres clôture de caisse",
                                "approbateurId", approbateur.toString(),
                                "motifAutorisation", "Responsable a verifie l'absence de livraison"))))
                .andReturn();
        assertThat(reponse.getResponse().getStatus())
                .as(reponse.getResponse().getContentAsString()).isEqualTo(200);
        JsonNode corps = objectMapper.readTree(reponse.getResponse().getContentAsString());
        assertThat(corps.get("statut").asText()).isEqualTo("ANNULEE");

        assertThat(jdbc.queryForMap("SELECT * FROM session_caisse WHERE id = ?", premiereSession))
                .isEqualTo(clatureAvant);
        assertThat(jdbc.queryForObject("SELECT statut FROM session_caisse WHERE id = ?",
                String.class, secondeSession)).isEqualTo("OUVERTE");
        assertThat(jdbc.queryForObject("SELECT statut FROM reservation WHERE id = ?",
                String.class, reservation)).isEqualTo("LIBEREE");
        assertThat(jdbc.queryForObject("""
                SELECT quantite_reservee FROM stock_depot
                WHERE produit_id = ? AND depot_id = ?
                """, BigDecimal.class, produit, depot)).isEqualByComparingTo("0");
        assertThat(jdbc.queryForObject("SELECT statut FROM vente WHERE id = ?", String.class, vente))
                .isEqualTo("ANNULEE");

        UUID remboursement = jdbc.queryForObject("""
                SELECT id FROM remboursement_client WHERE client_id = ?
                """, UUID.class, client);
        assertThat(jdbc.queryForObject("SELECT montant FROM remboursement_client WHERE id = ?",
                BigDecimal.class, remboursement)).isEqualByComparingTo("40000");
        assertThat(jdbc.queryForObject("SELECT statut FROM remboursement_client WHERE id = ?",
                String.class, remboursement)).isEqualTo("REALISE");
        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM operation_caisse
                WHERE remboursement_client_id = ? AND session_caisse_id = ? AND type = 'REMBOURSEMENT'
                """, Integer.class, remboursement, secondeSession)).isEqualTo(1);
        assertThat(jdbc.queryForObject("""
                SELECT total FROM facture WHERE vente_id = ? AND type = 'AVOIR'
                """, BigDecimal.class, vente)).isEqualByComparingTo("40000");
        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM autorisation_sur_place
                WHERE id_objet = ? AND type_action = 'VENTE_ANNULER'
                  AND approbateur_id = ? AND demandeur_id = ?
                """, Integer.class, vente, approbateur, auteur)).isEqualTo(1);
    }
}
