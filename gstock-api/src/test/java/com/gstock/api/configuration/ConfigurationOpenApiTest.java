package com.gstock.api.configuration;

import static org.assertj.core.api.Assertions.assertThat;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.junit.jupiter.api.Test;

class ConfigurationOpenApiTest {

    @Test
    void contrat_code_first_decrit_un_jeton_opaque_bearer() {
        OpenAPI contrat = new ConfigurationOpenApi().definitionApi();

        assertThat(contrat.getInfo().getTitle()).isEqualTo("G.STOCK API");
        assertThat(contrat.getSecurity()).isNotEmpty();
        SecurityScheme scheme = contrat.getComponents().getSecuritySchemes().get("jetonOpaque");
        assertThat(scheme).isNotNull();
        assertThat(scheme.getType()).isEqualTo(SecurityScheme.Type.HTTP);
        assertThat(scheme.getScheme()).isEqualTo("bearer");
        assertThat(scheme.getBearerFormat()).isEqualTo("opaque");
        assertThat(scheme.getDescription()).contains("pas un JWT");
    }
}
