package com.gstock.api.commun;

import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import tools.jackson.databind.JsonNode;
import com.gstock.api.IntegrationTestBase;
import com.gstock.api.commun.erreur.CodeErreur;
import com.gstock.api.commun.erreur.ExceptionMetier;
import com.gstock.api.commun.idempotence.Idempotent;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import static org.assertj.core.api.Assertions.assertThat;

class IdempotenceIT extends IntegrationTestBase {

    @TestConfiguration(proxyBeanMethods = false)
    @Import(ControleurEssai.class)
    static class ConfigurationEssai {
    }

    /** Endpoint de test only : aucune route metier n'est invente dans l'application. */
    @RestController
    @RequestMapping("/api/v1/essai-idempotence")
    static class ControleurEssai {

        @Idempotent
        @PostMapping("/valider")
        public Map<String, String> valider(@RequestBody Map<String, String> corps) {
            return Map.of("valeur", corps.getOrDefault("valeur", ""), "tirage", UUID.randomUUID().toString());
        }

        @Idempotent
        @PostMapping("/conditionnel")
        public Map<String, String> conditionnel(@RequestBody Map<String, Boolean> corps) {
            if (Boolean.TRUE.equals(corps.get("echouer"))) {
                throw ExceptionMetier.de(CodeErreur.TRANSITION_INTERDITE);
            }
            return Map.of("tirage", UUID.randomUUID().toString());
        }
    }

    private JsonNode poster(String chemin, String cle, String corps) throws Exception {
        var requete = post("/api/v1/essai-idempotence/" + chemin)
                .header("Authorization", "Bearer " + connexion())
                .contentType(APPLICATION_JSON)
                .content(corps);
        if (cle != null) {
            requete.header("Idempotency-Key", cle);
        }
        String contenu = mockMvc.perform(requete).andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(contenu);
    }

    @Test
    void meme_cle_et_meme_contenu_renvoie_la_reponse_precedente() throws Exception {
        JsonNode premier = poster("valider", "cle-rejeu-1", "{\"valeur\":\"A\"}");
        JsonNode second = poster("valider", "cle-rejeu-1", "{\"valeur\":\"A\"}");

        assertThat(premier.get("tirage").asText()).isNotBlank();
        assertThat(second.get("tirage").asText()).isEqualTo(premier.get("tirage").asText());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM cle_idempotence", Integer.class)).isEqualTo(1);
    }

    @Test
    void meme_cle_avec_un_contenu_different_est_un_conflit() throws Exception {
        poster("valider", "cle-conflit", "{\"valeur\":\"A\"}");
        JsonNode conflit = poster("valider", "cle-conflit", "{\"valeur\":\"B\"}");

        assertThat(conflit.get("code").asText()).isEqualTo("IDEMPOTENCE_CONFLIT");
    }

    @Test
    void cle_absente_est_refusee() throws Exception {
        JsonNode erreur = poster("valider", null, "{\"valeur\":\"A\"}");
        assertThat(erreur.get("code").asText()).isEqualTo("VALIDATION_ECHEC");
    }

    @Test
    void un_echecs_libere_la_cle_pour_un_renvoi() throws Exception {
        JsonNode echec = poster("conditionnel", "cle-echec", "{\"echouer\":true}");
        assertThat(echec.get("code").asText()).isEqualTo("TRANSITION_INTERDITE");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM cle_idempotence", Integer.class)).isZero();

        JsonNode reussi = poster("conditionnel", "cle-echec", "{\"echouer\":false}");
        assertThat(reussi.get("tirage").asText()).isNotBlank();
        JsonNode rejoue = poster("conditionnel", "cle-echec", "{\"echouer\":false}");
        assertThat(rejoue.get("tirage").asText()).isEqualTo(reussi.get("tirage").asText());
    }
}
