package com.gstock.api.administration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.gstock.api.IntegrationTestBase;
import com.gstock.api.j7.JeuDonneesJ7;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Administration réelle : utilisateurs, rôles, paramètres historisés, audit et sauvegardes. */
class AdministrationIT extends IntegrationTestBase {

    @Test
    void creation_dun_utilisateur_avec_role_et_perimetre_puis_refus_du_doublon() throws Exception {
        String jeton = connexion();
        UUID id = JeuDonneesJ7.nouvelId();
        String identifiant = "admin-it-" + id.toString().substring(0, 8);
        UUID depot = JeuDonneesJ7.depotPrincipal(jdbc);
        UUID caisse = creerCaisse("AI-" + id.toString().substring(0, 8));
        UUID roleVendeur = jdbc.queryForObject(
                "SELECT id FROM role WHERE nom = 'VENDEUR'", UUID.class);
        Map<String, Object> requete = Map.of(
                "id", id.toString(),
                "identifiant", identifiant,
                "nomComplet", "Utilisateur interface",
                "motDePasse", "MotDePasseFort123!",
                "roles", new String[]{roleVendeur.toString()},
                "depots", new String[]{depot.toString()},
                "caisses", new String[]{caisse.toString()});

        mockMvc.perform(post("/api/v1/admin/users")
                        .header("Authorization", "Bearer " + jeton)
                        .contentType(APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(requete)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(id.toString()))
                .andExpect(jsonPath("$.roles[0]").value("VENDEUR"))
                .andExpect(jsonPath("$.motDePasse").doesNotExist());

        mockMvc.perform(get("/api/v1/admin/users").header("Authorization", "Bearer " + jeton))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == '" + id + "')].identifiant").value(identifiant));

        Map<String, Object> doublon = Map.of(
                "id", JeuDonneesJ7.nouvelId().toString(),
                "identifiant", identifiant,
                "nomComplet", "Autre utilisateur",
                "motDePasse", "MotDePasseFort123!",
                "roles", new String[]{roleVendeur.toString()},
                "depots", new String[]{},
                "caisses", new String[]{});
        mockMvc.perform(post("/api/v1/admin/users")
                        .header("Authorization", "Bearer " + jeton)
                        .contentType(APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(doublon)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ECHEC"));

        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM utilisateur_role WHERE utilisateur_id = ?", Integer.class, id))
                .isEqualTo(1);
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM utilisateur_depot WHERE utilisateur_id = ?", Integer.class, id))
                .isEqualTo(1);
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM utilisateur_caisse WHERE utilisateur_id = ?", Integer.class, id))
                .isEqualTo(1);
    }

    @Test
    void perimetres_depots_et_caisses_sont_lus_depuis_le_serveur() throws Exception {
        String jeton = connexion();
        UUID depot = JeuDonneesJ7.depotPrincipal(jdbc);
        UUID caisse = creerCaisse("AI-PER-" + JeuDonneesJ7.nouvelId().toString().substring(0, 8));

        mockMvc.perform(get("/api/v1/admin/depots").header("Authorization", "Bearer " + jeton))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == '" + depot + "')].code").value("PRINCIPAL"));
        mockMvc.perform(get("/api/v1/admin/caisses").header("Authorization", "Bearer " + jeton))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == '" + caisse + "')].actif").value(true));
    }

    @Test
    void roles_et_permissions_sont_lus_depuis_le_serveur() throws Exception {
        String jeton = connexion();

        mockMvc.perform(get("/api/v1/admin/roles").header("Authorization", "Bearer " + jeton))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.nom == 'ADMINISTRATEUR')].permissions").exists());
        mockMvc.perform(get("/api/v1/admin/permissions").header("Authorization", "Bearer " + jeton))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.code == 'UTILISATEUR_GERER')].description").exists());
    }

    @Test
    void modification_dun_parametre_est_historisee_et_journalisee() throws Exception {
        String jeton = connexion();
        UUID parametreId = jdbc.queryForObject(
                "SELECT id FROM parametre WHERE cle = 'VALIDITE_DEVIS_JOURS'", UUID.class);

        mockMvc.perform(get("/api/v1/admin/parameters").header("Authorization", "Bearer " + jeton))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.cle == 'SEUIL_STOCK_BAS')].aFixer").value(false))
                .andExpect(jsonPath("$[?(@.cle == 'SEUIL_JUSTIFICATIF_DECAISSEMENT')].aFixer").value(true));

        mockMvc.perform(put("/api/v1/admin/parameters/" + parametreId)
                        .header("Authorization", "Bearer " + jeton)
                        .contentType(APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                Map.of("valeur", "31", "motif", "Delai valide par administrateur"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valeur").value("31"))
                .andExpect(jsonPath("$.version").value(1));

        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM historique_configuration
                WHERE parametre_id = ? AND ancienne_valeur = '30' AND nouvelle_valeur = '31'
                  AND motif = 'Delai valide par administrateur'
                """, Integer.class, parametreId)).isEqualTo(1);

        mockMvc.perform(get("/api/v1/admin/audit-log").header("Authorization", "Bearer " + jeton))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.action == 'PARAMETRE_MODIFIE')].valeurApres").value("31"));
    }

    @Test
    void liste_des_sauvegardes_et_interdiction_pour_un_vendeur() throws Exception {
        String jeton = connexion();
        mockMvc.perform(get("/api/v1/admin/backups").header("Authorization", "Bearer " + jeton))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());

        UUID vendeur = JeuDonneesJ7.creerUtilisateur(jdbc,
                new org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder().encode(MOT_DE_PASSE_TEST),
                "VENDEUR", "admin-it-vendeur-" + JeuDonneesJ7.nouvelId());
        String identifiant = jdbc.queryForObject(
                "SELECT identifiant FROM utilisateur WHERE id = ?", String.class, vendeur);
        String jetonVendeur = JeuDonneesJ7.connexion(mockMvc, objectMapper, identifiant, MOT_DE_PASSE_TEST);

        mockMvc.perform(get("/api/v1/admin/users").header("Authorization", "Bearer " + jetonVendeur))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/admin/parameters").header("Authorization", "Bearer " + jetonVendeur))
                .andExpect(status().isForbidden());
    }

    @Test
    void identifiant_non_v7_est_refuse_pour_un_utilisateur() throws Exception {
        String jeton = connexion();
        Map<String, Object> requete = Map.of(
                "id", UUID.randomUUID().toString(),
                "identifiant", "admin-it-invalide-" + UUID.randomUUID().toString().substring(0, 8),
                "nomComplet", "Utilisateur invalide",
                "motDePasse", "MotDePasseFort123!",
                "roles", new String[]{jdbc.queryForObject(
                        "SELECT id FROM role WHERE nom = 'VENDEUR'", UUID.class).toString()},
                "depots", new String[]{},
                "caisses", new String[]{});

        mockMvc.perform(post("/api/v1/admin/users")
                        .header("Authorization", "Bearer " + jeton)
                        .contentType(APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(requete)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ECHEC"));
    }

    private UUID creerCaisse(String code) {
        UUID id = JeuDonneesJ7.nouvelId();
        jdbc.update("""
                INSERT INTO caisse (id, code, nom, active) VALUES (?, ?, ?, TRUE)
                """, id, code, "Caisse " + code);
        return id;
    }
}
