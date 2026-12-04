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

/** S-13 : une vente partiellement livrée ne s'annule pas ; le reste se clôture avec avoir (RG-LIV-009). */
class ScenarioS13IT extends IntegrationTestBase {

    @Test
    void l_annulation_totale_est_refusee_puis_la_cloture_libere_le_reste() throws Exception {
        String jeton = connexion();
        UUID auteur = JeuDonneesJ6.administrateur(jdbc);
        UUID approbateur = JeuDonneesJ6.creerUtilisateurAvecRole(jdbc, "RESPONSABLE");
        UUID depot = JeuDonneesJ6.depotPrincipal(jdbc);
        UUID client = JeuDonneesJ6.creerClient(jdbc, "500000");
        UUID produit = JeuDonneesJ6.creerProduit(jdbc, "25000");
        JeuDonneesJ6.creerStock(jdbc, produit, depot, "4", "15000", auteur);
        UUID vente = JeuDonneesJ6.creerVenteAvecLignes(jdbc, client, "COMPTANT", "100000",
                List.of(new JeuDonneesJ6.Ligne(produit, depot, "4", "100000")));

        assertThat(mockMvc.perform(post("/api/v1/sales/" + vente + "/validate")
                        .header("Authorization", "Bearer " + jeton)
                        .header("Idempotency-Key", "j6-s13-val-" + vente)
                        .contentType(APPLICATION_JSON).content("{}"))
                .andReturn().getResponse().getStatus()).isEqualTo(200);
        UUID ligne = JeuDonneesJ6.ligneVente(jdbc, vente, produit);
        jdbc.update("""
                UPDATE ligne_vente SET quantite_livree = 2, statut_livraison = 'PARTIELLEMENT_LIVREE'
                WHERE id = ?
                """, ligne);
        JeuDonneesJ6.consommerReservation(jdbc, ligne, "2");
        UUID reservation = jdbc.queryForObject("SELECT id FROM reservation WHERE ligne_vente_id = ?",
                UUID.class, ligne);

        var refus = mockMvc.perform(post("/api/v1/sales/" + vente + "/cancel")
                        .header("Authorization", "Bearer " + jeton)
                        .header("Idempotency-Key", "j6-s13-ann-refus-" + vente)
                        .contentType(APPLICATION_JSON)
                        .content(JeuDonneesJ6.corps(objectMapper, Map.of(
                                "motif", "Annulation totale demandee",
                                "approbateurId", approbateur.toString(),
                                "motifAutorisation", "Demande a l'examen"))))
                .andReturn();
        assertThat(refus.getResponse().getStatus()).isEqualTo(409);
        JsonNode erreur = objectMapper.readTree(refus.getResponse().getContentAsString());
        assertThat(erreur.get("code").asText()).isEqualTo("ANNULATION_TOTALE_INTERDITE");

        UUID cloture = JeuDonneesJ6.nouvelId();
        var reponse = mockMvc.perform(post("/api/v1/sales/" + vente + "/close-remainder")
                        .header("Authorization", "Bearer " + jeton)
                        .header("Idempotency-Key", "j6-s13-clot-" + cloture)
                        .contentType(APPLICATION_JSON)
                        .content(JeuDonneesJ6.corps(objectMapper, Map.of(
                                "id", cloture.toString(),
                                "motif", "Le reste ne sera pas livre",
                                "approbateurId", approbateur.toString(),
                                "motifAutorisation", "Client a accepte la cloture partielle"))))
                .andReturn();
        assertThat(reponse.getResponse().getStatus())
                .as(reponse.getResponse().getContentAsString()).isEqualTo(201);
        JsonNode corps = objectMapper.readTree(reponse.getResponse().getContentAsString());
        assertThat(corps.get("reductionCreance").asText()).isEqualTo("50000.00");

        assertThat(jdbc.queryForObject("SELECT statut FROM reservation WHERE id = ?",
                String.class, reservation)).isEqualTo("LIBEREE");
        assertThat(jdbc.queryForObject("""
                SELECT quantite_reservee FROM stock_depot WHERE produit_id = ? AND depot_id = ?
                """, BigDecimal.class, produit, depot)).isEqualByComparingTo("0");
        assertThat(jdbc.queryForObject("SELECT quantite_cloturee FROM ligne_vente WHERE id = ?",
                BigDecimal.class, ligne)).isEqualByComparingTo("2");
        assertThat(jdbc.queryForObject("SELECT statut_livraison FROM ligne_vente WHERE id = ?",
                String.class, ligne)).isEqualTo("LIVREE");
        assertThat(jdbc.queryForObject("""
                SELECT COALESCE(SUM(montant), 0) FROM ajustement_creance
                WHERE vente_id = ? AND cloture_id = ?
                """, BigDecimal.class, vente, cloture)).isEqualByComparingTo("50000");
        assertThat(jdbc.queryForObject("""
                SELECT total FROM facture WHERE vente_id = ? AND type = 'AVOIR'
                """, BigDecimal.class, vente)).isEqualByComparingTo("50000");
        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM autorisation_sur_place
                WHERE id_objet = ? AND type_action = 'LIVRAISON_CLOTURER_RESTE'
                  AND approbateur_id = ?
                """, Integer.class, cloture, approbateur)).isEqualTo(1);
    }
}
