package com.gstock.api.j7;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.gstock.api.IntegrationTestBase;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import tools.jackson.databind.JsonNode;

/** RG-REP-003 et RG-SEC-011 : un export ne dépasse pas le périmètre et est journalisé. */
class ExportPerimetreIT extends IntegrationTestBase {

    private static final String MOT_DE_PASSE = "MotDePasseTest123!";

    @Autowired
    private PasswordEncoder encodeur;

    @Test
    void un_export_csv_ne_contient_que_les_depots_du_perimetre_et_est_journalise() throws Exception {
        String jetonAdmin = connexion();
        UUID responsable = JeuDonneesJ7.creerUtilisateur(jdbc, encodeur.encode(MOT_DE_PASSE),
                "RESPONSABLE", "j7-export-responsable-" + JeuDonneesJ7.nouvelId());
        UUID depotA = JeuDonneesJ7.depotPrincipal(jdbc);
        UUID depotB = JeuDonneesJ7.creerDepot(jdbc, "J7B-" + JeuDonneesJ7.nouvelId().toString().substring(24));
        JeuDonneesJ7.autoriserDepot(jdbc, responsable, depotA);
        String jetonResponsable = JeuDonneesJ7.connexion(mockMvc, objectMapper,
                jdbc.queryForObject("SELECT identifiant FROM utilisateur WHERE id = ?",
                        String.class, responsable), MOT_DE_PASSE);
        UUID client = JeuDonneesJ7.creerClient(jdbc, "500000");
        UUID produit = JeuDonneesJ7.creerProduit(jdbc, "20000");
        JeuDonneesJ7.creerStock(jdbc, produit, depotA, "5", "10000", responsable);
        JeuDonneesJ7.creerStock(jdbc, produit, depotB, "5", "10000", responsable);

        String numeroA = validerVente(jetonAdmin, client, produit, depotA, "20000");
        String numeroB = validerVente(jetonAdmin, client, produit, depotB, "20000");

        var reponse = mockMvc.perform(get("/api/v1/reports/ventes/export")
                        .header("Authorization", "Bearer " + jetonResponsable)
                        .param("format", "csv"))
                .andReturn();
        assertThat(reponse.getResponse().getStatus())
                .as(reponse.getResponse().getContentAsString()).isEqualTo(200);
        String csv = reponse.getResponse().getContentAsString();
        assertThat(csv).contains(numeroA).doesNotContain(numeroB);
        assertThat(csv).startsWith("numero;date;client;depot;total");

        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM journal_audit
                WHERE action = 'EXPORT_RAPPORT' AND acteur_id = ? AND motif LIKE '%ventes%'
                """, Integer.class, responsable)).isEqualTo(1);
    }

    private String validerVente(String jeton, UUID client, UUID produit, UUID depot, String montant)
            throws Exception {
        UUID vente = JeuDonneesJ7.creerVenteBrouillon(jdbc, client, montant);
        JeuDonneesJ7.ajouterLigne(jdbc, vente, produit, depot, "1", montant);
        var reponse = mockMvc.perform(post("/api/v1/sales/" + vente + "/validate")
                        .header("Authorization", "Bearer " + jeton)
                        .header("Idempotency-Key", "j7-export-val-" + vente)
                        .contentType(APPLICATION_JSON).content("{}"))
                .andReturn();
        assertThat(reponse.getResponse().getStatus())
                .as(reponse.getResponse().getContentAsString()).isEqualTo(200);
        JsonNode corps = objectMapper.readTree(reponse.getResponse().getContentAsString());
        return corps.get("numero").asText();
    }
}
