package com.gstock.api.administration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import tools.jackson.databind.JsonNode;
import com.gstock.api.IntegrationTestBase;
import org.junit.jupiter.api.Test;

class AuthentificationIT extends IntegrationTestBase {

    @Test
    void connexion_renvoie_un_jeton_opaque_et_les_permissions_effectives() throws Exception {
        String jeton = connexion();

        assertThat(jeton).isNotBlank().hasSizeGreaterThanOrEqualTo(43);
        String hache = jdbc.queryForObject("SELECT jeton_hache FROM session_utilisateur", String.class);
        assertThat(hache).hasSize(64).isNotEqualTo(jeton);

        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + jeton))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.identifiant").value("admin"))
                .andExpect(jsonPath("$.roles[0]").value("ADMINISTRATEUR"))
                .andExpect(jsonPath("$.permissions", org.hamcrest.Matchers.hasItem("FACTURE_LIRE")));
    }

    @Test
    void requete_sans_jeton_est_refusee_avec_le_format_derreur_complet() throws Exception {
        var resultat = mockMvc.perform(get("/api/v1/auth/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("SESSION_EXPIREE"))
                .andExpect(jsonPath("$.message").value("Votre session a expiré. Reconnectez-vous."))
                .andExpect(jsonPath("$.details").isMap())
                .andExpect(header().exists("X-Correlation-Id"))
                .andReturn();

        JsonNode corps = objectMapper.readTree(resultat.getResponse().getContentAsString());
        assertThat(corps.get("correlationId").asText())
                .isEqualTo(resultat.getResponse().getHeader("X-Correlation-Id"));
    }

    @Test
    void deconnexion_revoque_immediatement_le_jeton() throws Exception {
        String jeton = connexion();
        mockMvc.perform(post("/api/v1/auth/logout").header("Authorization", "Bearer " + jeton))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + jeton))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("SESSION_EXPIREE"));
    }

    @Test
    void cinq_echecs_verrouillent_le_compte_et_le_code_est_stable() throws Exception {
        String mauvaiseRequete = "{\"identifiant\":\"admin\",\"motDePasse\":\"mauvais\"}";
        for (int tentative = 1; tentative <= 4; tentative++) {
            mockMvc.perform(post("/api/v1/auth/login").contentType(APPLICATION_JSON).content(mauvaiseRequete))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.code").value("IDENTIFIANTS_INVALIDES"));
        }
        mockMvc.perform(post("/api/v1/auth/login").contentType(APPLICATION_JSON).content(mauvaiseRequete))
                .andExpect(status().isLocked())
                .andExpect(jsonPath("$.code").value("COMPTE_VERROUILLE"));

        Integer tentatives = jdbc.queryForObject(
                "SELECT tentatives_echouees FROM utilisateur WHERE identifiant = 'admin'", Integer.class);
        assertThat(tentatives).isEqualTo(5);
        assertThat(jdbc.queryForObject(
                "SELECT verrou_jusqua FROM utilisateur WHERE identifiant = 'admin'", java.sql.Timestamp.class))
                .isNotNull();

        String bonneRequete = "{\"identifiant\":\"admin\",\"motDePasse\":\"" + MOT_DE_PASSE_TEST + "\"}";
        mockMvc.perform(post("/api/v1/auth/login").contentType(APPLICATION_JSON).content(bonneRequete))
                .andExpect(status().isLocked())
                .andExpect(jsonPath("$.code").value("COMPTE_VERROUILLE"));
    }
}
