package com.gstock.api.referentiels;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.gstock.api.IntegrationTestBase;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Création des référentiels utilisables immédiatement dans une vente ou un approvisionnement. */
class ReferentielIT extends IntegrationTestBase {

    @Test
    void lectures_des_referentiels_necessaires_aux_formulaires() throws Exception {
        String jeton = connexion();

        mockMvc.perform(get("/api/v1/product-categories").header("Authorization", "Bearer " + jeton))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.nom == 'GENERAL')].id").exists());
        mockMvc.perform(get("/api/v1/measurement-units").header("Authorization", "Bearer " + jeton))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.code == 'PIECE')].precisionDecimales").value(0));
        mockMvc.perform(get("/api/v1/commercial-categories").header("Authorization", "Bearer " + jeton))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.nom == 'Detail')].id").exists());
    }

    @Test
    void creer_un_fournisseur_et_le_retrouver_dans_la_liste_des_achats() throws Exception {
        String jeton = connexion();
        UUID id = nouvelId();
        String code = "IF3-F-" + id.toString().substring(0, 8);
        Map<String, Object> requete = Map.of(
                "id", id.toString(), "code", code, "nom", "Fournisseur interface",
                "telephone", "0102030405");

        mockMvc.perform(post("/api/v1/suppliers")
                        .header("Authorization", "Bearer " + jeton)
                        .contentType(APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(requete)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(id.toString()))
                .andExpect(jsonPath("$.code").value(code))
                .andExpect(jsonPath("$.actif").value(true));

        mockMvc.perform(get("/api/v1/suppliers").header("Authorization", "Bearer " + jeton))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == '" + id + "')].nom").value("Fournisseur interface"));

        Map<String, Object> doublon = Map.of(
                "id", nouvelId().toString(), "code", code, "nom", "Autre fournisseur",
                "telephone", "");
        mockMvc.perform(post("/api/v1/suppliers")
                        .header("Authorization", "Bearer " + jeton)
                        .contentType(APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(doublon)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ECHEC"));
    }

    @Test
    void creer_un_client_et_le_retrouver_dans_la_liste_des_ventes() throws Exception {
        String jeton = connexion();
        UUID id = nouvelId();
        String code = "IF3-C-" + id.toString().substring(0, 8);
        UUID categorie = jdbc.queryForObject(
                "SELECT id FROM categorie_commerciale WHERE nom = 'Detail'", UUID.class);
        Map<String, Object> requete = Map.of(
                "id", id.toString(), "code", code, "nom", "Client interface",
                "telephone", "0506070809", "plafondCredit", "500000.00",
                "delaiPaiementJours", 7, "categorieCommercialeId", categorie.toString());

        mockMvc.perform(post("/api/v1/clients")
                        .header("Authorization", "Bearer " + jeton)
                        .contentType(APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(requete)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(id.toString()))
                .andExpect(jsonPath("$.plafondCredit").value("500000.00"))
                .andExpect(jsonPath("$.delaiPaiementJours").value(7));

        mockMvc.perform(get("/api/v1/clients").header("Authorization", "Bearer " + jeton))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == '" + id + "')].nom").value("Client interface"));

        Map<String, Object> delaiInvalide = Map.of(
                "id", nouvelId().toString(), "code", code + "-B", "nom", "Client invalide",
                "telephone", "", "plafondCredit", "",
                "delaiPaiementJours", 45, "categorieCommercialeId", categorie.toString());
        mockMvc.perform(post("/api/v1/clients")
                        .header("Authorization", "Bearer " + jeton)
                        .contentType(APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(delaiInvalide)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ECHEC"));
    }

    @Test
    void identifiant_non_v7_est_refuse_pour_une_creation() throws Exception {
        String jeton = connexion();
        Map<String, Object> requete = Map.of(
                "id", UUID.randomUUID().toString(), "code", "IF3-INVALIDE",
                "nom", "Fournisseur invalide", "telephone", "");

        mockMvc.perform(post("/api/v1/suppliers")
                        .header("Authorization", "Bearer " + jeton)
                        .contentType(APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(requete)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ECHEC"));
    }

    private UUID nouvelId() {
        return jdbc.queryForObject("SELECT uuidv7()", UUID.class);
    }
}
