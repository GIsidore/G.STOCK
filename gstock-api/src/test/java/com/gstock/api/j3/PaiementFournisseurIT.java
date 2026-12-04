package com.gstock.api.j3;

import static org.assertj.core.api.Assertions.assertThat;

import com.gstock.api.IntegrationTestBase;
import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** RG-ACH-002 : un paiement fournisseur regle l'achat mais ne touche jamais au stock. */
class PaiementFournisseurIT extends IntegrationTestBase {

    @Test
    void un_paiement_fournisseur_ne_cree_aucun_mouvement_de_stock() throws Exception {
        String jeton = connexion();
        UUID produit = JeuDonneesJ3.creerProduit(jdbc, JeuDonneesJ3.code("J3P"), "1000.00");
        UUID fournisseur = JeuDonneesJ3.creerFournisseur(jdbc, JeuDonneesJ3.code("FOU"));
        String depot = JeuDonneesJ3.depotPrincipal(jdbc);
        UUID achat = JeuDonneesJ3.nouvelId();
        assertThat(EchangesJ3.creerAchat(mockMvc, objectMapper, jeton, achat, fournisseur, produit,
                "10.000", "1000.00").getResponse().getStatus()).isEqualTo(201);
        UUID ligneAchat = jdbc.queryForObject(
                "SELECT id FROM ligne_achat WHERE achat_id = ?", UUID.class, achat);
        UUID reception = JeuDonneesJ3.nouvelId();
        EchangesJ3.creerReception(mockMvc, objectMapper, jeton, reception, achat, ligneAchat,
                depot, "10.000", 0);
        assertThat(EchangesJ3.validerReception(mockMvc, jeton, reception, "j3-paiement-rec-" + reception)
                .getResponse().getStatus()).isEqualTo(200);

        String sqlStock = """
                SELECT quantite_physique, valeur_stock, cump, version FROM stock_depot
                WHERE produit_id = ? AND depot_id = ?
                """;
        Object[] cleStock = {produit, UUID.fromString(depot)};
        Map<String, Object> avant = jdbc.queryForMap(sqlStock, cleStock);

        UUID paiement = JeuDonneesJ3.nouvelId();
        assertThat(EchangesJ3.payerFournisseur(mockMvc, objectMapper, jeton, achat, paiement, "5000.00")
                .getResponse().getStatus()).isEqualTo(201);

        Map<String, Object> apres = jdbc.queryForMap(sqlStock, cleStock);
        assertThat(apres).as("aucune colonne de stock ne change").isEqualTo(avant);
        BigDecimal montant = jdbc.queryForObject(
                "SELECT montant FROM paiement_fournisseur WHERE id = ?", BigDecimal.class, paiement);
        assertThat(montant).isEqualByComparingTo("5000.00");
        Integer mouvements = jdbc.queryForObject(
                "SELECT count(*) FROM mouvement_stock WHERE id_source = ?", Integer.class, paiement);
        assertThat(mouvements).isZero();
    }
}
