package com.gstock.api;

import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.gstock.api.commun.erreur.FiltreCorrelationId;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.ObjectMapper;

/** Base commune : base vierge par test, compte admin recreate par le runner au demarrage. */
@SpringBootTest(properties = {
        "gstock.admin.identifiant=admin",
        "gstock.admin.mot-de-passe=MotDePasseTest123!"
})
@Import(TestcontainersConfiguration.class)
public abstract class IntegrationTestBase {

    protected static final String MOT_DE_PASSE_TEST = "MotDePasseTest123!";

    @Autowired
    protected WebApplicationContext contexteWeb;

    @Autowired
    protected JdbcTemplate jdbc;

    @Autowired
    protected ObjectMapper objectMapper;

    @Autowired
    protected FiltreCorrelationId filtreCorrelationId;

    protected MockMvc mockMvc;

    @BeforeEach
    public void preparer() {
        // Les filtres @Component ne sont pas ajoutes automatiquement par webAppContextSetup :
        // on declare explicitement celui de correlation, puis la chaine de securite.
        mockMvc = MockMvcBuilders.webAppContextSetup(contexteWeb)
                .addFilters(filtreCorrelationId)
                .apply(springSecurity())
                .build();
        // TRUNCATE et non DELETE : les triggers d'immuabilite refusent DELETE sur ces tables.
        jdbc.update("""
                TRUNCATE TABLE session_utilisateur, cle_idempotence, journal_audit,
                             evenement_outbox, compteur_numerotation
                """);
        jdbc.update("""
                UPDATE utilisateur SET tentatives_echouees = 0, verrou_jusqua = NULL
                WHERE identifiant = 'admin'
                """);
    }

    protected String connexion() throws Exception {
        var resultat = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(APPLICATION_JSON)
                        .content("{\"identifiant\":\"admin\",\"motDePasse\":\"" + MOT_DE_PASSE_TEST + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(resultat.getResponse().getContentAsString()).get("jeton").asText();
    }
}
