package com.gstock.api.commun;

import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.gstock.api.IntegrationTestBase;
import org.junit.jupiter.api.Test;

class ErreursIT extends IntegrationTestBase {

    @Test
    void champs_invalides_sont_listes_sans_fuite_technique() throws Exception {
        mockMvc.perform(post("/api/v1/auth/login").contentType(APPLICATION_JSON)
                        .content("{\"identifiant\":\"\",\"motDePasse\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ECHEC"))
                .andExpect(jsonPath("$.details.champs").isArray())
                .andExpect(jsonPath("$.details.champs[?(@.champ == 'identifiant')]").exists())
                .andExpect(jsonPath("$.details.champs[?(@.champ == 'motDePasse')]").exists());
    }

    @Test
    void corps_json_illisible_donne_la_memme_forme_derreur() throws Exception {
        mockMvc.perform(post("/api/v1/auth/login").contentType(APPLICATION_JSON).content("{"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ECHEC"))
                .andExpect(jsonPath("$.correlationId").isNotEmpty());
    }

    @Test
    void route_inexistante_renvoie_ressource_introuvable_avec_correlation() throws Exception {
        String jeton = connexion();
        mockMvc.perform(get("/api/v1/route-inexistante").header("Authorization", "Bearer " + jeton))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RESSOURCE_INTROUVABLE"))
                .andExpect(header().exists("X-Correlation-Id"));
    }
}
