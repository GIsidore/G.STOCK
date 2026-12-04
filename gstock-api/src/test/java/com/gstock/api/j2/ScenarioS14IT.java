package com.gstock.api.j2;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.gstock.api.IntegrationTestBase;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;

/** S-14 : transfert A vers B au CUMP source, valeur totale conservée (RG-STK-007, RG-STK-015). */
class ScenarioS14IT extends IntegrationTestBase {

    @Test
    void transfert_recalcule_le_cump_de_la_cible_sans_creer_ni_detruire_de_valeur() throws Exception {
        String jeton = connexion();
        UUID auteur = JeuDonneesJ2.administrateur(jdbc);
        UUID produit = JeuDonneesJ2.creerProduit(
                jdbc, "S14-" + JeuDonneesJ2.nouvelId(), "STOCKABLE", "1500.00");
        UUID depotA = JeuDonneesJ2.creerDepot(jdbc, "S14A-" + JeuDonneesJ2.nouvelId().toString().substring(24));
        UUID depotB = JeuDonneesJ2.creerDepot(jdbc, "S14B-" + JeuDonneesJ2.nouvelId().toString().substring(24));
        JeuDonneesJ2.creerStock(jdbc, produit, depotA, "10", "1400.0000", auteur);
        JeuDonneesJ2.creerStock(jdbc, produit, depotB, "10", "1000.0000", auteur);
        UUID transfert = JeuDonneesJ2.nouvelId();

        assertThat(creerTransfert(jeton, transfert, depotA, depotB, produit, "10.000")
                .getResponse().getStatus()).isBetween(200, 299);
        String cle = "s14-" + transfert;
        MvcResult validation = validerTransfert(jeton, transfert, cle);
        assertThat(validation.getResponse().getStatus()).isEqualTo(200);

        Map<String, Object> cible = jdbc.queryForMap("""
                SELECT quantite_physique, valeur_stock, cump FROM stock_depot
                WHERE produit_id = ? AND depot_id = ?
                """, produit, depotB);
        assertThat((BigDecimal) cible.get("quantite_physique")).isEqualByComparingTo("20");
        assertThat((BigDecimal) cible.get("cump")).isEqualByComparingTo("1200");
        assertThat((BigDecimal) cible.get("valeur_stock")).isEqualByComparingTo("24000");

        Map<String, Object> source = jdbc.queryForMap("""
                SELECT quantite_physique, valeur_stock, cump FROM stock_depot
                WHERE produit_id = ? AND depot_id = ?
                """, produit, depotA);
        assertThat((BigDecimal) source.get("quantite_physique")).isEqualByComparingTo("0");
        assertThat((BigDecimal) source.get("valeur_stock")).as("résidu d'arrondi soldé").isEqualByComparingTo("0");
        assertThat((BigDecimal) source.get("cump")).isEqualByComparingTo("1400");

        BigDecimal valeurTotale = jdbc.queryForObject("""
                SELECT SUM(valeur_stock) FROM stock_depot
                WHERE produit_id = ? AND depot_id IN (?, ?)
                """, BigDecimal.class, produit, depotA, depotB);
        assertThat(valeurTotale).as("24 000 avant comme après le transfert").isEqualByComparingTo("24000");

        List<Map<String, Object>> mouvements = jdbc.queryForList("""
                SELECT type, delta_physique, cout_unitaire, delta_valeur, auteur_id, date_validation
                FROM mouvement_stock WHERE id_source = ?
                """, transfert);
        assertThat(mouvements).hasSize(2);
        Map<String, Object> sortie = mouvements.stream()
                .filter(m -> "TRANSFERT_SORTIE".equals(m.get("type"))).findFirst().orElseThrow();
        Map<String, Object> entree = mouvements.stream()
                .filter(m -> "TRANSFERT_ENTREE".equals(m.get("type"))).findFirst().orElseThrow();
        assertThat((BigDecimal) sortie.get("delta_physique")).isEqualByComparingTo("-10");
        assertThat((BigDecimal) entree.get("delta_physique")).isEqualByComparingTo("10");
        assertThat((BigDecimal) sortie.get("cout_unitaire")).isEqualByComparingTo("1400");
        assertThat((BigDecimal) entree.get("cout_unitaire")).as("CUMP de la source").isEqualByComparingTo("1400");
        assertThat((BigDecimal) sortie.get("delta_valeur")).isEqualByComparingTo("-14000");
        assertThat((BigDecimal) entree.get("delta_valeur")).isEqualByComparingTo("14000");
        assertThat(sortie.get("auteur_id")).isEqualTo(auteur);
        assertThat(sortie.get("date_validation")).isNotNull();

        MvcResult etatCible = mockMvc.perform(get("/api/v1/stock")
                        .param("produitId", produit.toString())
                        .param("depotId", depotB.toString())
                        .header("Authorization", "Bearer " + jeton))
                .andReturn();
        assertThat(etatCible.getResponse().getStatus()).isEqualTo(200);
        JsonNode json = objectMapper.readTree(etatCible.getResponse().getContentAsString());
        assertThat(new BigDecimal(json.get("quantitePhysique").asText())).isEqualByComparingTo("20");
        assertThat(new BigDecimal(json.get("cump").asText())).isEqualByComparingTo("1200");

        assertThat(validerTransfert(jeton, transfert, cle).getResponse().getStatus())
                .as("même clé et même contenu : réponse précédente, aucun mouvement supplémentaire")
                .isEqualTo(200);
        Integer apresRejeu = jdbc.queryForObject(
                "SELECT count(*) FROM mouvement_stock WHERE id_source = ?", Integer.class, transfert);
        assertThat(apresRejeu).isEqualTo(2);
    }

    @Test
    void transfert_superieur_au_disponible_est_refuse_sans_mouvement() throws Exception {
        String jeton = connexion();
        UUID auteur = JeuDonneesJ2.administrateur(jdbc);
        UUID produit = JeuDonneesJ2.creerProduit(
                jdbc, "S14-" + JeuDonneesJ2.nouvelId(), "STOCKABLE", "1500.00");
        UUID depotA = JeuDonneesJ2.creerDepot(jdbc, "S14A-" + JeuDonneesJ2.nouvelId().toString().substring(24));
        UUID depotB = JeuDonneesJ2.creerDepot(jdbc, "S14B-" + JeuDonneesJ2.nouvelId().toString().substring(24));
        JeuDonneesJ2.creerStock(jdbc, produit, depotA, "5", "1400.0000", auteur);
        UUID transfert = JeuDonneesJ2.nouvelId();

        creerTransfert(jeton, transfert, depotA, depotB, produit, "10.000");
        MvcResult refus = validerTransfert(jeton, transfert, "s14-refus-" + transfert);

        assertThat(refus.getResponse().getStatus()).isEqualTo(409);
        JsonNode corps = objectMapper.readTree(refus.getResponse().getContentAsString());
        assertThat(corps.get("code").asText()).isEqualTo("STOCK_INSUFFISANT");
        Integer mouvements = jdbc.queryForObject(
                "SELECT count(*) FROM mouvement_stock WHERE id_source = ?", Integer.class, transfert);
        assertThat(mouvements).as("aucun effet en cas d'échec (RG-GEN-005)").isZero();
        BigDecimal quantite = jdbc.queryForObject("""
                SELECT quantite_physique FROM stock_depot WHERE produit_id = ? AND depot_id = ?
                """, BigDecimal.class, produit, depotA);
        assertThat(quantite).isEqualByComparingTo("5");
    }

    private MvcResult creerTransfert(String jeton, UUID id, UUID source, UUID cible, UUID produit, String quantite)
            throws Exception {
        Map<String, Object> requete = Map.of(
                "id", id.toString(),
                "depotSourceId", source.toString(),
                "depotCibleId", cible.toString(),
                "lignes", List.of(Map.of("produitId", produit.toString(), "quantite", quantite)));
        return mockMvc.perform(post("/api/v1/stock-transfers")
                        .header("Authorization", "Bearer " + jeton)
                        .contentType(APPLICATION_JSON)
                        .content(JeuDonneesJ2.corps(objectMapper, requete)))
                .andReturn();
    }

    private MvcResult validerTransfert(String jeton, UUID id, String cle) throws Exception {
        return mockMvc.perform(post("/api/v1/stock-transfers/" + id + "/validate")
                        .header("Authorization", "Bearer " + jeton)
                        .header("Idempotency-Key", cle)
                        .header("X-Correlation-Id", cle)
                        .contentType(APPLICATION_JSON)
                        .content("{}"))
                .andReturn();
    }
}
