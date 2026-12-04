package com.gstock.api.j5;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.gstock.api.IntegrationTestBase;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

/** S-04 : acompte insuffisant, dérogation sur place distincte et motivée (RG-LIV-004, RG-SEC-006). */
class ScenarioS04IT extends IntegrationTestBase {

    @Test
    void la_livraison_est_bloquee_puis_autorisee_par_un_approbateur_distinct() throws Exception {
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
        UUID ligne = JeuDonneesJ5.ligneVente(jdbc, vente);

        assertThat(mockMvc.perform(post("/api/v1/sales/" + vente + "/validate")
                        .header("Authorization", "Bearer " + jeton)
                        .header("Idempotency-Key", "j5-s04-val-" + vente)
                        .contentType(APPLICATION_JSON).content("{}"))
                .andReturn().getResponse().getStatus()).isEqualTo(200);

        UUID acompte = JeuDonneesJ5.nouvelId();
        var encaissement = mockMvc.perform(post("/api/v1/payments")
                        .header("Authorization", "Bearer " + jeton)
                        .header("Idempotency-Key", "j5-s04-pai-" + acompte)
                        .contentType(APPLICATION_JSON)
                        .content(JeuDonneesJ5.corps(objectMapper, Map.of(
                                "id", acompte.toString(),
                                "clientId", client.toString(),
                                "modePaiementCode", "VIREMENT",
                                "montantRecu", "100000",
                                "venteId", vente.toString(),
                                "reference", "VIR-S04-" + acompte))))
                .andReturn();
        assertThat(encaissement.getResponse().getStatus()).isEqualTo(201);

        UUID livraison = JeuDonneesJ5.nouvelId();
        var refus = mockMvc.perform(post("/api/v1/deliveries")
                        .header("Authorization", "Bearer " + jeton)
                        .header("Idempotency-Key", "j5-s04-liv-refus-" + livraison)
                        .contentType(APPLICATION_JSON)
                        .content(JeuDonneesJ5.corps(objectMapper, Map.of(
                                "id", livraison.toString(),
                                "venteId", vente.toString(),
                                "lignes", Map.of(ligne.toString(), "4")))))
                .andReturn();
        assertThat(refus.getResponse().getStatus()).isEqualTo(409);
        JsonNode erreur = objectMapper.readTree(refus.getResponse().getContentAsString());
        assertThat(erreur.get("code").asText()).isEqualTo("ACOMPTE_MINIMUM_NON_ATTEINT");
        assertThat((Integer) jdbc.queryForObject(
                "SELECT count(*) FROM ligne_livraison WHERE ligne_vente_id = ?", Integer.class, ligne))
                .isZero();

        UUID approbateur = JeuDonneesJ5.creerUtilisateurAvecRole(jdbc, "RESPONSABLE");
        var forcee = mockMvc.perform(post("/api/v1/deliveries")
                        .header("Authorization", "Bearer " + jeton)
                        .header("Idempotency-Key", "j5-s04-liv-forcee-" + livraison)
                        .contentType(APPLICATION_JSON)
                        .content(JeuDonneesJ5.corps(objectMapper, Map.of(
                                "id", livraison.toString(),
                                "venteId", vente.toString(),
                                "lignes", Map.of(ligne.toString(), "4"),
                                "approbateurId", approbateur.toString(),
                                "motifAutorisation", "Client connu, acompte completera avant echeance"))))
                .andReturn();
        assertThat(forcee.getResponse().getStatus())
                .as(forcee.getResponse().getContentAsString()).isEqualTo(201);

        var autorisations = jdbc.queryForList("""
                SELECT type_action, demandeur_id, approbateur_id, permission_requise, motif
                FROM autorisation_sur_place WHERE id_objet = ?
                """, livraison);
        assertThat(autorisations).hasSize(1);
        assertThat(autorisations.getFirst().get("type_action")).isEqualTo("LIVRAISON_FORCER");
        assertThat(autorisations.getFirst().get("approbateur_id")).isEqualTo(approbateur);
        assertThat(autorisations.getFirst().get("motif"))
                .isEqualTo("Client connu, acompte completera avant echeance");
    }
}
