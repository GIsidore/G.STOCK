package com.gstock.api.j2;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.gstock.api.IntegrationTestBase;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** S-01 : une seule pièce disponible, deux ventes simultanées, un seul gagnant (RG-STK-001). */
class ScenarioS01IT extends IntegrationTestBase {

    private record Resultat(int statut, String corps) {
    }

    @Test
    void deux_ventes_simultanees_une_seule_validee_et_l_autre_en_stock_insuffisant() throws Exception {
        String jeton = connexion();
        UUID auteur = JeuDonneesJ2.administrateur(jdbc);
        String depot = JeuDonneesJ2.depotPrincipal(jdbc);
        UUID produit = JeuDonneesJ2.creerProduit(
                jdbc, "S01-" + JeuDonneesJ2.nouvelId(), "STOCKABLE", "150000.00");
        UUID stock = JeuDonneesJ2.creerStock(jdbc, produit, UUID.fromString(depot), "1", "100000.0000", auteur);
        UUID venteA = JeuDonneesJ2.creerVente(jdbc, produit, UUID.fromString(depot), "1");
        UUID venteB = JeuDonneesJ2.creerVente(jdbc, produit, UUID.fromString(depot), "1");

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch depart = new CountDownLatch(1);
        try {
            Callable<Resultat> tacheA = () -> {
                depart.await();
                return valider(jeton, venteA, "s01-a-" + venteA);
            };
            Callable<Resultat> tacheB = () -> {
                depart.await();
                return valider(jeton, venteB, "s01-b-" + venteB);
            };
            Future<Resultat> futureA = pool.submit(tacheA);
            Future<Resultat> futureB = pool.submit(tacheB);
            depart.countDown();

            List<Resultat> resultats = List.of(
                    futureA.get(60, TimeUnit.SECONDS), futureB.get(60, TimeUnit.SECONDS));
            verifierResultats(resultats, venteA, venteB, stock);
        } finally {
            pool.shutdownNow();
        }
    }

    private Resultat valider(String jeton, UUID vente, String cle) throws Exception {
        MvcResult resultat = mockMvc.perform(post("/api/v1/sales/" + vente + "/validate")
                        .header("Authorization", "Bearer " + jeton)
                        .header("Idempotency-Key", cle)
                        .header("X-Correlation-Id", cle)
                        .contentType(APPLICATION_JSON)
                        .content("{}"))
                .andReturn();
        return new Resultat(resultat.getResponse().getStatus(), resultat.getResponse().getContentAsString());
    }

    private void verifierResultats(List<Resultat> resultats, UUID venteA, UUID venteB, UUID stock)
            throws Exception {
        assertThat(resultats).as("route de validation de vente absente").noneMatch(r -> r.statut() == 404);
        long reussites = resultats.stream().filter(r -> r.statut() == 200 || r.statut() == 201).count();
        assertThat(reussites).as("Une seule vente doit être validée").isEqualTo(1);

        Resultat refus = resultats.stream()
                .filter(r -> r.statut() == 409)
                .findFirst()
                .orElseThrow(() -> new AssertionError("La deuxième vente doit être refusée avec 409 : " + resultats));
        JsonNode corpsRefus = objectMapper.readTree(refus.corps());
        assertThat(corpsRefus.get("code").asText()).isEqualTo("STOCK_INSUFFISANT");
        assertThat(corpsRefus.get("correlationId").asText()).isNotBlank();
        assertThat(refus.corps()).doesNotContain("org.postgresql", "Exception", "SELECT ");

        Map<UUID, String> statuts = new java.util.HashMap<>();
        jdbc.query("SELECT id, statut FROM vente WHERE id IN (?, ?)",
                (RowCallbackHandler) rs -> statuts.put(
                        UUID.fromString(rs.getString("id")), rs.getString("statut")),
                venteA, venteB);
        assertThat(statuts.values()).containsExactlyInAnyOrder("VALIDEE", "BROUILLON");

        Integer reservations = jdbc.queryForObject("""
                SELECT count(*) FROM reservation r
                JOIN ligne_vente l ON l.id = r.ligne_vente_id
                WHERE l.vente_id IN (?, ?) AND r.statut = 'ACTIVE'
                """, Integer.class, venteA, venteB);
        assertThat(reservations).as("Une seule réservation active d'une pièce").isEqualTo(1);

        Map<String, Object> etat = jdbc.queryForMap("""
                SELECT quantite_physique, quantite_reservee, quantite_en_controle, quantite_bloquee
                FROM stock_depot WHERE id = ?
                """, stock);
        assertThat((BigDecimal) etat.get("quantite_physique")).isEqualByComparingTo("1");
        assertThat((BigDecimal) etat.get("quantite_reservee")).isEqualByComparingTo("1");
        assertThat((BigDecimal) etat.get("quantite_en_controle")).isEqualByComparingTo("0");
        assertThat((BigDecimal) etat.get("quantite_bloquee")).isEqualByComparingTo("0");

        Integer sorties = jdbc.queryForObject(
                "SELECT count(*) FROM mouvement_stock WHERE stock_depot_id = ? AND type = 'SORTIE_LIVRAISON'",
                Integer.class, stock);
        assertThat(sorties).as("La validation réserve, elle ne sort pas le stock (D-02)").isZero();
    }
}
