package com.gstock.api.j7;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.gstock.api.IntegrationTestBase;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import tools.jackson.databind.JsonNode;

/** S-11 : après 8 jours sans paiement, alerte au Responsable sans annuler ni libérer (RG-STK-006, RG-NOT). */
class ScenarioS11IT extends IntegrationTestBase {

    private static final String MOT_DE_PASSE = "MotDePasseTest123!";

    @Autowired
    private PasswordEncoder encodeur;

    @Test
    void l_alerte_apres_huit_jours_ne_resout_pas_la_vente_et_la_lecture_ne_la_traite_pas() throws Exception {
        UUID responsable = JeuDonneesJ7.creerUtilisateur(jdbc, encodeur.encode(MOT_DE_PASSE),
                "RESPONSABLE", "j7-s11-responsable-" + JeuDonneesJ7.nouvelId());
        String identifiantResponsable = jdbc.queryForObject(
                "SELECT identifiant FROM utilisateur WHERE id = ?", String.class, responsable);
        String jetonResponsable = JeuDonneesJ7.connexion(mockMvc, objectMapper,
                identifiantResponsable, MOT_DE_PASSE);
        UUID depot = JeuDonneesJ7.depotPrincipal(jdbc);
        UUID client = JeuDonneesJ7.creerClient(jdbc, "500000");
        UUID produit = JeuDonneesJ7.creerProduit(jdbc, "40000");
        JeuDonneesJ7.creerStock(jdbc, produit, depot, "1", "25000", responsable);
        UUID vente = JeuDonneesJ7.creerVenteValideeSansPaiement(jdbc, client, produit, depot,
                "40000", "8");

        var liste = mockMvc.perform(get("/api/v1/notifications")
                        .header("Authorization", "Bearer " + jetonResponsable))
                .andReturn();
        assertThat(liste.getResponse().getStatus())
                .as(liste.getResponse().getContentAsString()).isEqualTo(200);
        JsonNode alertes = objectMapper.readTree(liste.getResponse().getContentAsString());
        JsonNode alerte = null;
        for (JsonNode candidate : alertes) {
            if ("VENTE_SANS_PAIEMENT".equals(candidate.path("type").asText())
                    && vente.toString().equals(candidate.path("idObjetLie").asText())) {
                alerte = candidate;
                break;
            }
        }
        assertThat(alerte).as(liste.getResponse().getContentAsString()).isNotNull();
        UUID notification = UUID.fromString(alerte.get("id").asText());
        UUID roleResponsable = jdbc.queryForObject("SELECT id FROM role WHERE nom = 'RESPONSABLE'", UUID.class);
        assertThat(jdbc.queryForObject("SELECT destinataire_role_id FROM notification WHERE id = ?",
                UUID.class, notification)).isEqualTo(roleResponsable);
        assertThat(jdbc.queryForObject("SELECT statut FROM vente WHERE id = ?", String.class, vente))
                .isEqualTo("VALIDEE");
        assertThat(jdbc.queryForObject("""
                SELECT statut FROM reservation r JOIN ligne_vente lv ON lv.id = r.ligne_vente_id
                WHERE lv.vente_id = ?
                """, String.class, vente)).isEqualTo("ACTIVE");

        var lecture = mockMvc.perform(post("/api/v1/notifications/" + notification + "/read")
                        .header("Authorization", "Bearer " + jetonResponsable)
                        .contentType(APPLICATION_JSON).content("{}"))
                .andReturn();
        assertThat(lecture.getResponse().getStatus()).isEqualTo(200);
        assertThat(jdbc.queryForObject("SELECT lu_le FROM notification WHERE id = ?",
                java.sql.Timestamp.class, notification)).isNotNull();
        assertThat(jdbc.queryForObject("SELECT traitee_le FROM notification WHERE id = ?",
                java.sql.Timestamp.class, notification)).isNull();

        var apresLecture = mockMvc.perform(get("/api/v1/notifications")
                        .header("Authorization", "Bearer " + jetonResponsable))
                .andReturn();
        assertThat(objectMapper.readTree(apresLecture.getResponse().getContentAsString()).toString())
                .contains(notification.toString());

        var traitement = mockMvc.perform(post("/api/v1/notifications/" + notification + "/traiter")
                        .header("Authorization", "Bearer " + jetonResponsable)
                        .contentType(APPLICATION_JSON)
                        .content(JeuDonneesJ7.corps(objectMapper, Map.of(
                                "motif", "Client relance : paiement attendu, reservation maintenue"))))
                .andReturn();
        assertThat(traitement.getResponse().getStatus())
                .as(traitement.getResponse().getContentAsString()).isEqualTo(200);
        assertThat(jdbc.queryForObject("SELECT traitee_le FROM notification WHERE id = ?",
                java.sql.Timestamp.class, notification)).isNotNull();
        assertThat(jdbc.queryForObject("SELECT motif_cloture FROM notification WHERE id = ?",
                String.class, notification)).contains("reservation maintenue");
        assertThat(jdbc.queryForObject("SELECT statut FROM vente WHERE id = ?", String.class, vente))
                .isEqualTo("VALIDEE");
    }
}
