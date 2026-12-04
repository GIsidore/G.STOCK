package com.gstock.api.j3;

import static org.assertj.core.api.Assertions.assertThat;

import com.gstock.api.IntegrationTestBase;
import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** J3 : seule une reception validee entre en stock ; les frais d'approche enterent dans le CUMP. */
class AchatReceptionIT extends IntegrationTestBase {

    @Test
    void deux_receptions_avec_frais_donent_un_cump_exact_et_le_rejeu_ne_double_pas() throws Exception {
        String jeton = connexion();
        UUID produit = JeuDonneesJ3.creerProduit(jdbc, JeuDonneesJ3.code("J3A"), "1000.00");
        UUID fournisseur = JeuDonneesJ3.creerFournisseur(jdbc, JeuDonneesJ3.code("FOU"));
        String depot = JeuDonneesJ3.depotPrincipal(jdbc);
        UUID achat = JeuDonneesJ3.nouvelId();

        assertThat(EchangesJ3.creerAchat(mockMvc, objectMapper, jeton, achat, fournisseur, produit,
                "20.000", "1000.00").getResponse().getStatus()).isEqualTo(201);
        UUID ligneAchat = jdbc.queryForObject(
                "SELECT id FROM ligne_achat WHERE achat_id = ?", UUID.class, achat);

        Integer stockAvant = jdbc.queryForObject(
                "SELECT count(*) FROM stock_depot WHERE produit_id = ?", Integer.class, produit);
        assertThat(stockAvant).as("un achat en brouillon ne cree aucun stock").isZero();

        UUID receptionA = JeuDonneesJ3.nouvelId();
        assertThat(EchangesJ3.creerReception(mockMvc, objectMapper, jeton, receptionA, achat, ligneAchat,
                depot, "10.000", 500).getResponse().getStatus()).isEqualTo(201);
        String cleA = "j3-reception-a-" + receptionA;
        assertThat(EchangesJ3.validerReception(mockMvc, jeton, receptionA, cleA)
                .getResponse().getStatus()).isEqualTo(200);

        UUID receptionB = JeuDonneesJ3.nouvelId();
        assertThat(EchangesJ3.creerReception(mockMvc, objectMapper, jeton, receptionB, achat, ligneAchat,
                depot, "10.000", 0).getResponse().getStatus()).isEqualTo(201);
        String cleB = "j3-reception-b-" + receptionB;
        assertThat(EchangesJ3.validerReception(mockMvc, jeton, receptionB, cleB)
                .getResponse().getStatus()).isEqualTo(200);

        Map<String, Object> stock = jdbc.queryForMap("""
                SELECT quantite_physique, valeur_stock, cump FROM stock_depot
                WHERE produit_id = ? AND depot_id = ?
                """, produit, UUID.fromString(depot));
        assertThat((BigDecimal) stock.get("quantite_physique")).isEqualByComparingTo("20");
        assertThat((BigDecimal) stock.get("valeur_stock")).isEqualByComparingTo("20500");
        assertThat((BigDecimal) stock.get("cump")).isEqualByComparingTo("1025");

        Map<String, Object> premiere = jdbc.queryForMap("""
                SELECT cout_marchandise, frais_approche_repartis, cout_revient_unitaire, mouvement_id
                FROM ligne_reception WHERE reception_id = ?
                """, receptionA);
        assertThat((BigDecimal) premiere.get("cout_marchandise")).isEqualByComparingTo("10000");
        assertThat((BigDecimal) premiere.get("frais_approche_repartis")).isEqualByComparingTo("500");
        assertThat((BigDecimal) premiere.get("cout_revient_unitaire")).isEqualByComparingTo("1050");
        assertThat(premiere.get("mouvement_id")).isNotNull();

        Map<String, Object> seconde = jdbc.queryForMap("""
                SELECT cout_marchandise, frais_approche_repartis, cout_revient_unitaire
                FROM ligne_reception WHERE reception_id = ?
                """, receptionB);
        assertThat((BigDecimal) seconde.get("cout_revient_unitaire"))
                .as("aucun frais sur la seconde reception")
                .isEqualByComparingTo("1000");
        assertThat((BigDecimal) seconde.get("frais_approche_repartis")).isEqualByComparingTo("0");

        Integer mouvements = jdbc.queryForObject("""
                SELECT count(*) FROM mouvement_stock
                WHERE type = 'ENTREE_RECEPTION' AND id_source IN (?, ?)
                """, Integer.class, receptionA, receptionB);
        assertThat(mouvements).isEqualTo(2);

        BigDecimal recu = jdbc.queryForObject("""
                SELECT quantite_recue FROM ligne_achat WHERE id = ?
                """, BigDecimal.class, ligneAchat);
        assertThat(recu).isEqualByComparingTo("20");

        assertThat(EchangesJ3.validerReception(mockMvc, jeton, receptionA, cleA)
                .getResponse().getStatus()).as("rejeu idempotent").isEqualTo(200);
        Integer apresRejeu = jdbc.queryForObject("""
                SELECT count(*) FROM mouvement_stock
                WHERE type = 'ENTREE_RECEPTION' AND id_source IN (?, ?)
                """, Integer.class, receptionA, receptionB);
        assertThat(apresRejeu).isEqualTo(2);
    }
}
