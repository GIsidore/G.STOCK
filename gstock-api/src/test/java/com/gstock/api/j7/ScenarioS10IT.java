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

/** S-10 : l'approbateur doit être distinct du demandeur, même avec de bons identifiants (RG-SEC-006). */
class ScenarioS10IT extends IntegrationTestBase {

    private static final String MOT_DE_PASSE = "MotDePasseTest123!";

    @Autowired
    private PasswordEncoder encodeur;

    @Test
    void le_demandeur_ne_peut_pas_s_auto_autoriser() throws Exception {
        UUID vendeur = JeuDonneesJ7.creerUtilisateur(jdbc, encodeur.encode(MOT_DE_PASSE),
                "VENDEUR", "j7-s10-vendeur-" + JeuDonneesJ7.nouvelId());
        UUID responsable = JeuDonneesJ7.creerUtilisateur(jdbc, encodeur.encode(MOT_DE_PASSE),
                "RESPONSABLE", "j7-s10-responsable-" + JeuDonneesJ7.nouvelId());
        String identifiantVendeur = jdbc.queryForObject(
                "SELECT identifiant FROM utilisateur WHERE id = ?", String.class, vendeur);
        String identifiantResponsable = jdbc.queryForObject(
                "SELECT identifiant FROM utilisateur WHERE id = ?", String.class, responsable);
        String jeton = JeuDonneesJ7.connexion(mockMvc, objectMapper, identifiantVendeur, MOT_DE_PASSE);
        UUID client = JeuDonneesJ7.creerClient(jdbc, "500000");
        UUID produit = JeuDonneesJ7.creerProduit(jdbc, "50000");
        UUID depot = JeuDonneesJ7.depotPrincipal(jdbc);
        JeuDonneesJ7.creerStock(jdbc, produit, depot, "10", "30000", vendeur);

        UUID vente = JeuDonneesJ7.nouvelId();
        Map<String, Object> corps = Map.of(
                "id", vente.toString(),
                "clientId", client.toString(),
                "modeReglement", "COMPTANT",
                "lignes", List.of(Map.of(
                        "produitId", produit.toString(),
                        "depotId", depot.toString(),
                        "quantite", "2",
                        "prixUnitaire", "50000",
                        "remise", "10000")),
                "remiseGlobale", "0",
                "autorisation", Map.of(
                        "identifiant", identifiantVendeur,
                        "motDePasse", MOT_DE_PASSE,
                        "motif", "Le vendeur tente de s'auto-autoriser"));

        var reponse = mockMvc.perform(post("/api/v1/sales")
                        .header("Authorization", "Bearer " + jeton)
                        .header("Idempotency-Key", "j7-s10-" + vente)
                        .contentType(APPLICATION_JSON)
                        .content(JeuDonneesJ7.corps(objectMapper, corps)))
                .andReturn();
        assertThat(reponse.getResponse().getStatus())
                .as(reponse.getResponse().getContentAsString()).isEqualTo(403);
        JsonNode erreur = objectMapper.readTree(reponse.getResponse().getContentAsString());
        assertThat(erreur.get("code").asText()).isEqualTo("AUTORISATION_INVALIDE");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM vente WHERE id = ?", Integer.class, vente))
                .isZero();

        UUID autreVente = JeuDonneesJ7.nouvelId();
        Map<String, Object> motDePasseErrone = new java.util.LinkedHashMap<>(corps);
        motDePasseErrone.put("id", autreVente.toString());
        motDePasseErrone.put("autorisation", Map.of(
                "identifiant", identifiantResponsable,
                "motDePasse", "MauvaisMotDePasse123!",
                "motif", "Mot de passe incorrect"));
        var refus = mockMvc.perform(post("/api/v1/sales")
                        .header("Authorization", "Bearer " + jeton)
                        .header("Idempotency-Key", "j7-s10-mauvais-" + autreVente)
                        .contentType(APPLICATION_JSON)
                        .content(JeuDonneesJ7.corps(objectMapper, motDePasseErrone)))
                .andReturn();
        assertThat(refus.getResponse().getStatus()).isEqualTo(403);
        assertThat(objectMapper.readTree(refus.getResponse().getContentAsString()).get("code").asText())
                .isEqualTo("AUTORISATION_INVALIDE");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM autorisation_sur_place WHERE demandeur_id = ?",
                Integer.class, vendeur))
                .as("Aucune trace ne doit etre ecrite pour une autorisation refusee").isZero();
    }
}
