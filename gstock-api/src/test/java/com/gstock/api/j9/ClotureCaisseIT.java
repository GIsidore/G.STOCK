package com.gstock.api.j9;

import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.gstock.api.IntegrationTestBase;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** RG-EXP-001 : une clôture de caisse est enregistrée et demande la sauvegarde automatique. */
class ClotureCaisseIT extends IntegrationTestBase {

    @Test
    void cloture_demande_la_sauvegarde_et_calcule_l_ecart() throws Exception {
        UUID caisse = UUID.fromString("00000000-0000-7000-8000-000000000411");
        UUID session = UUID.fromString("00000000-0000-7000-8000-000000000410");
        String jeton = connexion();
        jdbc.update("INSERT INTO caisse (id, code, nom, active) VALUES (?, 'J9', 'Caisse J9', TRUE)",
                caisse);
        jdbc.update("""
                INSERT INTO session_caisse (id, caisse_id, responsable_id, fond_initial)
                VALUES (?, ?, (SELECT id FROM utilisateur WHERE identifiant = 'admin'), 100000)
                """, session, caisse);

        mockMvc.perform(post("/api/v1/cash-sessions/close")
                        .header("Authorization", "Bearer " + jeton)
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"sessionId":"%s","montantCompte":100500,"motifEcart":"Fonds comptes"}
                                """.formatted(session)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statut").value("CLOTUREE"))
                .andExpect(jsonPath("$.ecart").value(500))
                .andExpect(jsonPath("$.sauvegardeDeclenchee").exists());

        org.assertj.core.api.Assertions.assertThat(jdbc.queryForObject("""
                SELECT statut FROM session_caisse WHERE id = ?
                """, String.class, session)).isEqualTo("CLOTUREE");
    }
}
