package com.gstock.api.j7;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.gstock.api.IntegrationTestBase;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

/** RG-IMP-001 à 005 : simulation obligatoire, rejets sans écrasement et imports atomiques. */
class ImportSimulationIT extends IntegrationTestBase {

    @Test
    void les_produits_valides_sont_importes_les_conflits_jamais_ecrases() throws Exception {
        String jeton = connexion();
        UUID produitExistant = JeuDonneesJ7.creerProduit(jdbc, "1000");
        String codeExistant = jdbc.queryForObject(
                "SELECT code FROM produit WHERE id = ?", String.class, produitExistant);
        String nouveauCode = "J7IMP-" + JeuDonneesJ7.nouvelId().toString().substring(24);
        String contenu = "code;nom;prix\n"
                + codeExistant + ";Produit duplique;1000\n"
                + nouveauCode + ";Produit importe;2500\n"
                + "J7ERREUR;Produit sans prix;\n";

        UUID importId = preparer(jeton, "PRODUIT", "produits.csv", contenu);
        JsonNode simulation = simuler(jeton, importId);
        assertThat(simulation.get("valides").asInt()).isEqualTo(1);
        assertThat(simulation.get("conflits").asInt()).isEqualTo(1);
        assertThat(simulation.get("erreurs").asInt()).isEqualTo(1);

        var confirmation = mockMvc.perform(post("/api/v1/imports/" + importId + "/confirm")
                        .header("Authorization", "Bearer " + jeton)
                        .contentType(APPLICATION_JSON).content("{}"))
                .andReturn();
        assertThat(confirmation.getResponse().getStatus())
                .as(confirmation.getResponse().getContentAsString()).isEqualTo(200);
        JsonNode corps = objectMapper.readTree(confirmation.getResponse().getContentAsString());
        assertThat(corps.get("importes").asInt()).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT nom FROM produit WHERE code = ?",
                String.class, nouveauCode)).isEqualTo("Produit importe");
        assertThat(jdbc.queryForObject("SELECT nom FROM produit WHERE code = ?",
                String.class, codeExistant)).isEqualTo("Produit J5");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM produit WHERE code = 'J7ERREUR'",
                Integer.class)).isZero();

        var rejeu = mockMvc.perform(post("/api/v1/imports")
                        .header("Authorization", "Bearer " + jeton)
                        .contentType(APPLICATION_JSON)
                        .content(JeuDonneesJ7.corps(objectMapper, Map.of(
                                "typeDonnees", "PRODUIT", "nomFichier", "produits.csv",
                                "contenu", contenu))))
                .andReturn();
        assertThat(rejeu.getResponse().getStatus()).isEqualTo(409);
        assertThat(objectMapper.readTree(rejeu.getResponse().getContentAsString()).get("code").asText())
                .isEqualTo("CONFLIT_DONNEES");
    }

    @Test
    void un_stock_initial_avec_une_ligne_invalide_n_est_jamais_execute() throws Exception {
        String jeton = connexion();
        UUID depot = JeuDonneesJ7.depotPrincipal(jdbc);
        String codeDepot = jdbc.queryForObject("SELECT code FROM depot WHERE id = ?", String.class, depot);
        UUID valide = JeuDonneesJ7.creerProduit(jdbc, "1000");
        UUID invalide = JeuDonneesJ7.creerProduit(jdbc, "1000");
        String codeValide = jdbc.queryForObject("SELECT code FROM produit WHERE id = ?", String.class, valide);
        String codeInvalide = jdbc.queryForObject("SELECT code FROM produit WHERE id = ?",
                String.class, invalide);
        String contenu = "codeProduit;codeDepot;quantite;cout\n"
                + codeValide + ";" + codeDepot + ";2;1000\n"
                + codeInvalide + ";" + codeDepot + ";3;\n";

        UUID importId = preparer(jeton, "STOCK_INITIAL", "stocks.csv", contenu);
        JsonNode simulation = simuler(jeton, importId);
        assertThat(simulation.get("valides").asInt()).isEqualTo(1);
        assertThat(simulation.get("erreurs").asInt()).isEqualTo(1);

        var confirmation = mockMvc.perform(post("/api/v1/imports/" + importId + "/confirm")
                        .header("Authorization", "Bearer " + jeton)
                        .contentType(APPLICATION_JSON).content("{}"))
                .andReturn();
        assertThat(confirmation.getResponse().getStatus()).isEqualTo(400);
        assertThat(objectMapper.readTree(confirmation.getResponse().getContentAsString()).get("code").asText())
                .isEqualTo("VALIDATION_ECHEC");
        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM stock_depot WHERE produit_id IN (?, ?)
                """, Integer.class, valide, invalide)).isZero();
        assertThat(jdbc.queryForObject("SELECT statut FROM import_fichier WHERE id = ?",
                String.class, importId)).isEqualTo("SIMULE");
    }

    private UUID preparer(String jeton, String type, String nomFichier, String contenu) throws Exception {
        var reponse = mockMvc.perform(post("/api/v1/imports")
                        .header("Authorization", "Bearer " + jeton)
                        .contentType(APPLICATION_JSON)
                        .content(JeuDonneesJ7.corps(objectMapper, Map.of(
                                "typeDonnees", type, "nomFichier", nomFichier, "contenu", contenu))))
                .andReturn();
        assertThat(reponse.getResponse().getStatus())
                .as(reponse.getResponse().getContentAsString()).isEqualTo(201);
        return UUID.fromString(objectMapper.readTree(reponse.getResponse().getContentAsString())
                .get("id").asText());
    }

    private JsonNode simuler(String jeton, UUID importId) throws Exception {
        var reponse = mockMvc.perform(post("/api/v1/imports/" + importId + "/simulate")
                        .header("Authorization", "Bearer " + jeton)
                        .contentType(APPLICATION_JSON).content("{}"))
                .andReturn();
        assertThat(reponse.getResponse().getStatus())
                .as(reponse.getResponse().getContentAsString()).isEqualTo(200);
        return objectMapper.readTree(reponse.getResponse().getContentAsString());
    }
}
