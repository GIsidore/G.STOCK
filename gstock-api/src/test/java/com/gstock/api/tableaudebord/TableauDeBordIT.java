package com.gstock.api.tableaudebord;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.gstock.api.IntegrationTestBase;
import com.gstock.api.j7.JeuDonneesJ7;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import tools.jackson.databind.JsonNode;

/** Le tableau de bord affiche des chiffres calculés par le backend, jamais par le navigateur. */
class TableauDeBordIT extends IntegrationTestBase {

    @Autowired
    private PasswordEncoder encodeur;

    @Test
    void le_resume_affiche_les_ventes_le_stock_et_les_creances_reels() throws Exception {
        String jeton = connexion();
        JsonNode avant = lireResume(jeton);
        UUID admin = JeuDonneesJ7.administrateur(jdbc);
        UUID depot = JeuDonneesJ7.depotPrincipal(jdbc);
        UUID client = JeuDonneesJ7.creerClient(jdbc, "1000000");
        UUID produit = JeuDonneesJ7.creerProduit(jdbc, "150000");
        JeuDonneesJ7.creerStock(jdbc, produit, depot, "20", "120000", admin);
        JeuDonneesJ7.creerVenteValideeSansPaiement(jdbc, client, produit, depot, "150000", "0");

        JsonNode apres = lireResume(jeton);
        assertThat(apres.get("ventesAujourdhui").asInt()).isEqualTo(avant.get("ventesAujourdhui").asInt() + 1);
        assertThat(apres.get("ventesMois").asInt()).isEqualTo(avant.get("ventesMois").asInt() + 1);
        assertThat(difference(apres, avant, "chiffreAffairesMois")).isEqualByComparingTo("150000.00");
        assertThat(difference(apres, avant, "valeurStock")).isEqualByComparingTo("2400000.00");
        assertThat(montant(apres, "creancesRestantes")).isEqualByComparingTo(montant(avant, "creancesRestantes"));
    }

    @Test
    void le_perimetre_et_les_permissions_du_vendeur_sont_respectes() throws Exception {
        UUID admin = JeuDonneesJ7.administrateur(jdbc);
        UUID depotPrincipal = JeuDonneesJ7.depotPrincipal(jdbc);
        UUID produit = JeuDonneesJ7.creerProduit(jdbc, "150000");
        JeuDonneesJ7.creerStock(jdbc, produit, depotPrincipal, "10", "120000", admin);

        UUID vendeur = JeuDonneesJ7.creerUtilisateur(jdbc, encodeur.encode(MOT_DE_PASSE_TEST),
                "VENDEUR", "tb-vendeur-" + JeuDonneesJ7.nouvelId());
        JeuDonneesJ7.autoriserDepot(jdbc, vendeur,
                JeuDonneesJ7.creerDepot(jdbc, "TB-" + JeuDonneesJ7.nouvelId().toString().substring(0, 8)));
        String identifiant = jdbc.queryForObject(
                "SELECT identifiant FROM utilisateur WHERE id = ?", String.class, vendeur);
        String jeton = JeuDonneesJ7.connexion(mockMvc, objectMapper, identifiant, MOT_DE_PASSE_TEST);

        mockMvc.perform(get("/api/v1/dashboard/summary")
                        .header("Authorization", "Bearer " + jeton))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ventesAujourdhui").value(0))
                .andExpect(jsonPath("$.valeurStock").value("0.00"))
                .andExpect(jsonPath("$.creancesRestantes").doesNotExist())
                .andExpect(jsonPath("$.paiementsAVerifier").doesNotExist());
    }

    @Test
    void les_graphiques_utilisent_les_ventes_et_le_stock_reels() throws Exception {
        String jeton = connexion();
        JsonNode avant = lireGraphiques(jeton);
        UUID admin = JeuDonneesJ7.administrateur(jdbc);
        UUID depot = JeuDonneesJ7.depotPrincipal(jdbc);
        String nomDepot = jdbc.queryForObject("SELECT nom FROM depot WHERE id = ?", String.class, depot);
        UUID client = JeuDonneesJ7.creerClient(jdbc, "1000000");
        UUID produit = JeuDonneesJ7.creerProduit(jdbc, "150000");
        JeuDonneesJ7.creerStock(jdbc, produit, depot, "20", "120000", admin);

        JeuDonneesJ7.creerVenteValideeSansPaiement(jdbc, client, produit, depot, "150000", "0");
        JeuDonneesJ7.creerVenteValideeSansPaiement(jdbc, client, produit, depot, "90000", "2");

        JsonNode apres = lireGraphiques(jeton);
        assertThat(apres.get("ventesParJour")).hasSize(7);
        assertThat(nombre(point(apres, "ventesParJour", apres.get("ventesParJour").get(6).get("libelle").asText()))
                .longValue())
                .isEqualTo(nombre(point(avant, "ventesParJour",
                        avant.get("ventesParJour").get(6).get("libelle").asText())).longValue() + 1);
        assertThat(apres.get("stockParDepot")).isNotEmpty();
        assertThat(nombre(point(apres, "stockParDepot", nomDepot))
                .subtract(nombre(point(avant, "stockParDepot", nomDepot))))
                .isEqualByComparingTo("2400000.00");
    }

    @Test
    void les_graphiques_sont_absents_pour_un_profil_sans_acces_aux_chiffres() throws Exception {
        UUID caissier = JeuDonneesJ7.creerUtilisateur(jdbc, encodeur.encode(MOT_DE_PASSE_TEST),
                "CAISSIER", "tb-caissier-" + JeuDonneesJ7.nouvelId());
        String identifiant = jdbc.queryForObject(
                "SELECT identifiant FROM utilisateur WHERE id = ?", String.class, caissier);
        String jeton = JeuDonneesJ7.connexion(mockMvc, objectMapper, identifiant, MOT_DE_PASSE_TEST);

        mockMvc.perform(get("/api/v1/dashboard/charts")
                        .header("Authorization", "Bearer " + jeton))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ventesParJour").doesNotExist())
                .andExpect(jsonPath("$.stockParDepot").doesNotExist());
    }

    @Test
    void les_graphiques_requierent_une_session_authentifiee() throws Exception {
        mockMvc.perform(get("/api/v1/dashboard/charts"))
                .andExpect(status().isUnauthorized());
    }

    private JsonNode lireResume(String jeton) throws Exception {
        String corps = mockMvc.perform(get("/api/v1/dashboard/summary")
                        .header("Authorization", "Bearer " + jeton))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(corps);
    }

    private JsonNode lireGraphiques(String jeton) throws Exception {
        String corps = mockMvc.perform(get("/api/v1/dashboard/charts")
                        .header("Authorization", "Bearer " + jeton))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(corps);
    }

    private static JsonNode point(JsonNode graphiques, String serie, String libelle) {
        for (JsonNode point : graphiques.get(serie)) {
            if (point.get("libelle").asText().equals(libelle)) {
                return point;
            }
        }
        throw new AssertionError("Point introuvable dans " + serie + " : " + libelle);
    }

    private static BigDecimal nombre(JsonNode point) {
        return new BigDecimal(point.get("valeur").asText());
    }

    private static BigDecimal montant(JsonNode resume, String cle) {
        return new BigDecimal(resume.get(cle).asText());
    }

    private static BigDecimal difference(JsonNode apres, JsonNode avant, String cle) {
        return montant(apres, cle).subtract(montant(avant, cle));
    }
}
