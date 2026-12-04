package com.gstock.api.configuration;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Contrat code-first : le backend reste l'autorite, la documentation en est generee. */
@Configuration
public class ConfigurationOpenApi {

    private static final String JETON = "jetonOpaque";

    @Bean
    public OpenAPI definitionApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("G.STOCK API")
                        .version("1.0")
                        .description("API de gestion commerciale et de stock. "
                                + "Document de gestion, non fiscal. Montants en FCFA entiers."))
                .addSecurityItem(new SecurityRequirement().addList(JETON))
                .components(new Components().addSecuritySchemes(JETON, new SecurityScheme()
                        .type(SecurityScheme.Type.HTTP)
                        .scheme("bearer")
                        .bearerFormat("opaque")
                        .description("Jeton opaque reçu de POST /api/v1/auth/login. "
                                + "Ce n'est pas un JWT : le serveur le hache et le révoque immédiatement.")));
    }
}
