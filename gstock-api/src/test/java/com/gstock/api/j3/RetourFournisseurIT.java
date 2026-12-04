package com.gstock.api.j3;

import static org.assertj.core.api.Assertions.assertThat;

import com.gstock.api.IntegrationTestBase;
import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

/** RG-ACH-006 et RG-ACH-008 : le retour fournisseur sort au CUMP et ne depasse jamais le recu. */
class RetourFournisseurIT extends IntegrationTestBase {

    @Test
    void retour_valide_sort_du_stock_au_cump_et_emet_un_avoir() throws Exception {
        String jeton = connexion();
        UUID produit = JeuDonneesJ3.creerProduit(jdbc, JeuDonneesJ3.code("J3R"), "1000.00");
        UUID fournisseur = JeuDonneesJ3.creerFournisseur(jdbc, JeuDonneesJ3.code("FOU"));
        String depot = JeuDonneesJ3.depotPrincipal(jdbc);
        UUID reception = preparerReception(jeton, produit, fournisseur, depot, "10.000");
        UUID ligneReception = jdbc.queryForObject(
                "SELECT id FROM ligne_reception WHERE reception_id = ?", UUID.class, reception);

        UUID retour = JeuDonneesJ3.nouvelId();
        String cle = "j3-retour-" + retour;
        assertThat(EchangesJ3.creerRetourFournisseur(mockMvc, objectMapper, jeton, retour,
                ligneReception, "4.000", cle).getResponse().getStatus()).isEqualTo(200);

        Map<String, Object> stock = jdbc.queryForMap("""
                SELECT quantite_physique, valeur_stock, cump FROM stock_depot
                WHERE produit_id = ? AND depot_id = ?
                """, produit, UUID.fromString(depot));
        assertThat((BigDecimal) stock.get("quantite_physique")).isEqualByComparingTo("6");
        assertThat((BigDecimal) stock.get("valeur_stock")).isEqualByComparingTo("6000");
        assertThat((BigDecimal) stock.get("cump")).isEqualByComparingTo("1000");

        Map<String, Object> mouvement = jdbc.queryForMap("""
                SELECT type, delta_physique, cout_unitaire, delta_valeur FROM mouvement_stock
                WHERE id_source = ?
                """, retour);
        assertThat(mouvement.get("type")).isEqualTo("SORTIE_RETOUR_FOURNISSEUR");
        assertThat((BigDecimal) mouvement.get("delta_physique")).isEqualByComparingTo("-4");
        assertThat((BigDecimal) mouvement.get("cout_unitaire")).isEqualByComparingTo("1000");
        assertThat((BigDecimal) mouvement.get("delta_valeur")).isEqualByComparingTo("-4000");

        String statut = jdbc.queryForObject(
                "SELECT statut FROM retour_fournisseur WHERE id = ?", String.class, retour);
        assertThat(statut).isEqualTo("VALIDE");
        BigDecimal avoir = jdbc.queryForObject("""
                SELECT montant FROM avoir_fournisseur WHERE retour_fournisseur_id = ?
                """, BigDecimal.class, retour);
        assertThat(avoir).as("avoir calcule au prix d'achat").isEqualByComparingTo("4000");

        assertThat(EchangesJ3.creerRetourFournisseur(mockMvc, objectMapper, jeton, retour,
                ligneReception, "4.000", cle).getResponse().getStatus()).as("rejeu idempotent").isEqualTo(200);
        Integer mouvements = jdbc.queryForObject(
                "SELECT count(*) FROM mouvement_stock WHERE id_source = ?", Integer.class, retour);
        assertThat(mouvements).isEqualTo(1);
    }

    @Test
    void un_retour_superieur_au_recu_est_refuse_sans_toucher_au_stock() throws Exception {
        String jeton = connexion();
        UUID produit = JeuDonneesJ3.creerProduit(jdbc, JeuDonneesJ3.code("J3X"), "1000.00");
        UUID fournisseur = JeuDonneesJ3.creerFournisseur(jdbc, JeuDonneesJ3.code("FOU"));
        String depot = JeuDonneesJ3.depotPrincipal(jdbc);
        UUID reception = preparerReception(jeton, produit, fournisseur, depot, "10.000");
        UUID ligneReception = jdbc.queryForObject(
                "SELECT id FROM ligne_reception WHERE reception_id = ?", UUID.class, reception);
        UUID retour = JeuDonneesJ3.nouvelId();

        var reponse = EchangesJ3.creerRetourFournisseur(mockMvc, objectMapper, jeton, retour,
                ligneReception, "11.000", "j3-refus-" + retour).getResponse();
        assertThat(reponse.getStatus()).isEqualTo(400);
        JsonNode corps = objectMapper.readTree(reponse.getContentAsString());
        assertThat(corps.get("code").asText()).isEqualTo("VALIDATION_ECHEC");

        BigDecimal physique = jdbc.queryForObject("""
                SELECT quantite_physique FROM stock_depot WHERE produit_id = ? AND depot_id = ?
                """, BigDecimal.class, produit, UUID.fromString(depot));
        assertThat(physique).isEqualByComparingTo("10");
        Integer mouvements = jdbc.queryForObject(
                "SELECT count(*) FROM mouvement_stock WHERE id_source = ?", Integer.class, retour);
        assertThat(mouvements).isZero();
    }

    private UUID preparerReception(String jeton, UUID produit, UUID fournisseur, String depot, String quantite)
            throws Exception {
        UUID achat = JeuDonneesJ3.nouvelId();
        EchangesJ3.creerAchat(mockMvc, objectMapper, jeton, achat, fournisseur, produit, quantite, "1000.00");
        UUID ligneAchat = jdbc.queryForObject(
                "SELECT id FROM ligne_achat WHERE achat_id = ?", UUID.class, achat);
        UUID reception = JeuDonneesJ3.nouvelId();
        EchangesJ3.creerReception(mockMvc, objectMapper, jeton, reception, achat, ligneAchat,
                depot, quantite, 0);
        assertThat(EchangesJ3.validerReception(mockMvc, jeton, reception, "j3-retour-rec-" + reception)
                .getResponse().getStatus()).isEqualTo(200);
        return reception;
    }
}
