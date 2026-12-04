package com.gstock.api.j2;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.gstock.api.IntegrationTestBase;
import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;

/** Invariants catalogue nécessaires à J2 : identifiant client, code unique, service non stockable. */
class CatalogueIT extends IntegrationTestBase {

    @Test
    void creation_avec_identifiant_client_et_refus_dun_code_duplique() throws Exception {
        String jeton = connexion();
        UUID id = JeuDonneesJ2.nouvelId();
        String code = "CAT-" + id.toString().substring(0, 8);
        Map<String, Object> requete = Map.of(
                "id", id.toString(),
                "code", code,
                "nom", "Cahier A4",
                "type", "STOCKABLE",
                "prixStandard", "1500.00",
                "categorieId", JeuDonneesJ2.categorieProduit(),
                "uniteId", JeuDonneesJ2.unitePiece());

        MvcResult creation = mockMvc.perform(post("/api/v1/products")
                        .header("Authorization", "Bearer " + jeton)
                        .contentType(APPLICATION_JSON)
                        .content(JeuDonneesJ2.corps(objectMapper, requete)))
                .andReturn();
        assertThat(creation.getResponse().getStatus()).isEqualTo(201);

        Map<String, Object> ligne = jdbc.queryForMap("""
                SELECT code, nom, type, prix_standard, actif FROM produit WHERE id = ?
                """, id);
        assertThat(ligne.get("code")).isEqualTo(code);
        assertThat(ligne.get("nom")).isEqualTo("Cahier A4");
        assertThat(ligne.get("type")).isEqualTo("STOCKABLE");
        assertThat((BigDecimal) ligne.get("prix_standard")).isEqualByComparingTo("1500.00");
        assertThat(ligne.get("actif")).isEqualTo(true);

        Map<String, Object> doublon = Map.of(
                "id", JeuDonneesJ2.nouvelId().toString(),
                "code", code,
                "nom", "Autre cahier",
                "type", "STOCKABLE",
                "prixStandard", "1500.00",
                "categorieId", JeuDonneesJ2.categorieProduit(),
                "uniteId", JeuDonneesJ2.unitePiece());
        MvcResult refus = mockMvc.perform(post("/api/v1/products")
                        .header("Authorization", "Bearer " + jeton)
                        .contentType(APPLICATION_JSON)
                        .content(JeuDonneesJ2.corps(objectMapper, doublon)))
                .andReturn();
        assertThat(refus.getResponse().getStatus()).isEqualTo(400);
        JsonNode corps = objectMapper.readTree(refus.getResponse().getContentAsString());
        assertThat(corps.get("code").asText()).isEqualTo("VALIDATION_ECHEC");
        assertThat(corps.get("details").get("champs").toString()).contains("code");
    }

    @Test
    void un_produit_de_type_service_ne_peut_pas_recevoir_de_stock() throws Exception {
        String jeton = connexion();
        UUID produit = JeuDonneesJ2.creerProduit(
                jdbc, "SERVICE-" + JeuDonneesJ2.nouvelId(), "SERVICE", "5000.00");
        String depot = JeuDonneesJ2.depotPrincipal(jdbc);

        Map<String, Object> mouvement = Map.of(
                "type", "ENTREE_STOCK_INITIAL",
                "produitId", produit.toString(),
                "depotId", depot,
                "quantite", "1.000",
                "coutUnitaire", "1000.0000",
                "typeSource", "TEST",
                "idSource", JeuDonneesJ2.nouvelId().toString());
        MvcResult refus = mockMvc.perform(post("/api/v1/stock-movements")
                        .header("Authorization", "Bearer " + jeton)
                        .contentType(APPLICATION_JSON)
                        .content(JeuDonneesJ2.corps(objectMapper, mouvement)))
                .andReturn();

        int statut = refus.getResponse().getStatus();
        assertThat(statut).as("RG-CAT-011 : aucun stock pour un service").isBetween(400, 499).isNotEqualTo(404);
        JsonNode corps = objectMapper.readTree(refus.getResponse().getContentAsString());
        assertThat(corps.get("code").asText()).isNotEqualTo("RESSOURCE_INTROUVABLE");
        Integer lignes = jdbc.queryForObject(
                "SELECT count(*) FROM stock_depot WHERE produit_id = ?", Integer.class, produit);
        assertThat(lignes).isZero();
    }
}
