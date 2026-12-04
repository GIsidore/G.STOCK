package com.gstock.api.j7;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.gstock.api.IntegrationTestBase;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import tools.jackson.databind.JsonNode;

/** S-17 : un bloc d'autorisation ne vaut que pour l'opération qui le porte (RG-SEC-006, RG-SEC-013). */
class ScenarioS17IT extends IntegrationTestBase {

    private static final String MOT_DE_PASSE = "MotDePasseTest123!";

    @Autowired
    private PasswordEncoder encodeur;

    @Test
    void la_remise_au_dela_du_plafond_est_autorisee_une_seule_fois() throws Exception {
        UUID vendeur = JeuDonneesJ7.creerUtilisateur(jdbc, encodeur.encode(MOT_DE_PASSE),
                "VENDEUR", "j7-s17-vendeur-" + JeuDonneesJ7.nouvelId());
        UUID responsable = JeuDonneesJ7.creerUtilisateur(jdbc, encodeur.encode(MOT_DE_PASSE),
                "RESPONSABLE", "j7-s17-responsable-" + JeuDonneesJ7.nouvelId());
        String identifiantResponsable = jdbc.queryForObject(
                "SELECT identifiant FROM utilisateur WHERE id = ?", String.class, responsable);
        String jeton = JeuDonneesJ7.connexion(mockMvc, objectMapper,
                jdbc.queryForObject("SELECT identifiant FROM utilisateur WHERE id = ?",
                        String.class, vendeur), MOT_DE_PASSE);
        UUID client = JeuDonneesJ7.creerClient(jdbc, "500000");
        UUID produit = JeuDonneesJ7.creerProduit(jdbc, "50000");
        UUID depot = JeuDonneesJ7.depotPrincipal(jdbc);
        JeuDonneesJ7.creerStock(jdbc, produit, depot, "10", "30000", vendeur);

        UUID premiereVente = JeuDonneesJ7.nouvelId();
        Map<String, Object> corps = Map.of(
                "id", premiereVente.toString(),
                "clientId", client.toString(),
                "modeReglement", "COMPTANT",
                "lignes", List.of(Map.of(
                        "produitId", produit.toString(),
                        "depotId", depot.toString(),
                        "quantite", "2",
                        "prixUnitaire", "50000",
                        "remise", "10000")),
                "remiseGlobale", "0");
        String cle = "j7-s17-" + premiereVente;

        var refus = mockMvc.perform(post("/api/v1/sales")
                        .header("Authorization", "Bearer " + jeton)
                        .header("Idempotency-Key", cle)
                        .contentType(APPLICATION_JSON)
                        .content(JeuDonneesJ7.corps(objectMapper, corps)))
                .andReturn();
        assertThat(refus.getResponse().getStatus()).as(refus.getResponse().getContentAsString()).isEqualTo(422);
        JsonNode erreur = objectMapper.readTree(refus.getResponse().getContentAsString());
        assertThat(erreur.get("code").asText()).isEqualTo("REMISE_AU_DELA_DU_PLAFOND");
        assertThat(erreur.path("details").path("autorisationPossible").asBoolean()).isTrue();

        Map<String, Object> avecAutorisation = new java.util.LinkedHashMap<>(corps);
        avecAutorisation.put("autorisation", Map.of(
                "identifiant", identifiantResponsable,
                "motDePasse", MOT_DE_PASSE,
                "motif", "Remise exceptionnelle validee par le responsable"));
        var acceptee = mockMvc.perform(post("/api/v1/sales")
                        .header("Authorization", "Bearer " + jeton)
                        .header("Idempotency-Key", cle)
                        .contentType(APPLICATION_JSON)
                        .content(JeuDonneesJ7.corps(objectMapper, avecAutorisation)))
                .andReturn();
        assertThat(acceptee.getResponse().getStatus())
                .as(acceptee.getResponse().getContentAsString()).isEqualTo(201);

        assertThat(jdbc.queryForObject("SELECT count(*) FROM autorisation_sur_place WHERE id_objet = ?",
                Integer.class, premiereVente)).isEqualTo(1);
        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM autorisation_sur_place
                WHERE id_objet = ? AND approbateur_id = ? AND demandeur_id = ?
                  AND permission_requise = 'VENTE_AUTORISER_REMISE'
                """, Integer.class, premiereVente, responsable, vendeur)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT remise_appliquee FROM ligne_vente WHERE vente_id = ?",
                java.math.BigDecimal.class, premiereVente)).isEqualByComparingTo("10000");

        UUID secondeVente = JeuDonneesJ7.nouvelId();
        Map<String, Object> rejoue = new java.util.LinkedHashMap<>(avecAutorisation);
        rejoue.put("id", secondeVente.toString());
        var rejeu = mockMvc.perform(post("/api/v1/sales")
                        .header("Authorization", "Bearer " + jeton)
                        .header("Idempotency-Key", "j7-s17-rejeu-" + secondeVente)
                        .contentType(APPLICATION_JSON)
                        .content(JeuDonneesJ7.corps(objectMapper, rejoue)))
                .andReturn();
        assertThat(rejeu.getResponse().getStatus())
                .as(rejeu.getResponse().getContentAsString()).isEqualTo(403);
        JsonNode refusRejeu = objectMapper.readTree(rejeu.getResponse().getContentAsString());
        assertThat(refusRejeu.get("code").asText()).isEqualTo("AUTORISATION_REQUISE");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM vente WHERE id = ?",
                Integer.class, secondeVente)).isZero();
    }
}
