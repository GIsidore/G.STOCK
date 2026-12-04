package com.gstock.api.commun;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.gstock.api.IntegrationTestBase;
import org.junit.jupiter.api.Test;

class SanteIT extends IntegrationTestBase {

    @Test
    void sante_accessible_sans_authentification_sans_details_techniques() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.components").doesNotExist());
    }

    @Test
    void sante_verifie_la_base_avant_de_declarer_l_application_prete() throws Exception {
        // L'indicateur interroge PostgreSQL : une base injoignable doit donner DOWN.
        var indicateur = new com.gstock.api.commun.sante.IndicateurBase(
                jdbc.getDataSource());
        org.assertj.core.api.Assertions.assertThat(indicateur.health().getStatus().getCode())
                .isEqualTo("UP");

        mockMvc.perform(get("/actuator/health/readiness"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
        mockMvc.perform(get("/actuator/health/liveness"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    void sante_refuse_de_declarer_l_application_prete_si_la_base_est_injoignable() {
        // Un DataSource volontairement ferme doit produire DOWN, jamais UP.
        var sourceFermee = new org.springframework.jdbc.datasource.SingleConnectionDataSource(
                "jdbc:postgresql://127.0.0.1:1/inexistant", "x", "x", true);
        var indicateur = new com.gstock.api.commun.sante.IndicateurBase(sourceFermee);
        org.assertj.core.api.Assertions.assertThat(indicateur.health().getStatus().getCode())
                .isEqualTo("DOWN");
    }
}
