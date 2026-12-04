package com.gstock.api.j3;

import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.ObjectMapper;

/** Appels API J3 partagés : le contrat des tests fixe celui du backend. */
final class EchangesJ3 {

    private EchangesJ3() {
    }

    static MvcResult creerAchat(MockMvc mockMvc, ObjectMapper mapper, String jeton, UUID achatId,
            UUID fournisseurId, UUID produitId, String quantite, String prixUnitaire) throws Exception {
        Map<String, Object> requete = Map.of(
                "id", achatId.toString(),
                "fournisseurId", fournisseurId.toString(),
                "nomFournisseur", "Fournisseur J3",
                "lignes", List.of(Map.of(
                        "produitId", produitId.toString(),
                        "quantiteCommandee", quantite,
                        "prixUnitaire", prixUnitaire)));
        return poster(mockMvc, mapper, jeton, "/api/v1/purchases", requete, null);
    }

    static MvcResult creerReception(MockMvc mockMvc, ObjectMapper mapper, String jeton, UUID receptionId,
            UUID achatId, UUID ligneAchatId, String depotId, String quantite, int frais) throws Exception {
        List<Map<String, Object>> fraisApproche = frais == 0
                ? List.of()
                : List.of(Map.of("nature", "TRANSPORT", "montant", String.valueOf(frais) + ".00",
                        "methodeRepartition", "VALEUR"));
        Map<String, Object> requete = Map.of(
                "id", receptionId.toString(),
                "depotId", depotId,
                "lignes", List.of(Map.of("ligneAchatId", ligneAchatId.toString(), "quantite", quantite)),
                "fraisApproche", fraisApproche);
        return poster(mockMvc, mapper, jeton, "/api/v1/purchases/" + achatId + "/receptions", requete, null);
    }

    static MvcResult validerReception(MockMvc mockMvc, String jeton, UUID receptionId, String cle)
            throws Exception {
        return mockMvc.perform(post("/api/v1/receptions/" + receptionId + "/validate")
                        .header("Authorization", "Bearer " + jeton)
                        .header("Idempotency-Key", cle)
                        .header("X-Correlation-Id", cle)
                        .contentType(APPLICATION_JSON)
                        .content("{}"))
                .andReturn();
    }

    static MvcResult payerFournisseur(MockMvc mockMvc, ObjectMapper mapper, String jeton, UUID achatId,
            UUID paiementId, String montant) throws Exception {
        Map<String, Object> requete = Map.of(
                "id", paiementId.toString(),
                "modePaiementCode", "ESPECES",
                "montant", montant);
        return poster(mockMvc, mapper, jeton, "/api/v1/purchases/" + achatId + "/payments", requete, null);
    }

    static MvcResult creerRetourFournisseur(MockMvc mockMvc, ObjectMapper mapper, String jeton,
            UUID retourId, UUID ligneReceptionId, String quantite, String cle) throws Exception {
        Map<String, Object> requete = Map.of(
                "id", retourId.toString(),
                "lignes", List.of(Map.of("ligneReceptionId", ligneReceptionId.toString(), "quantite", quantite)));
        return poster(mockMvc, mapper, jeton, "/api/v1/supplier-returns", requete, cle);
    }

    private static MvcResult poster(MockMvc mockMvc, ObjectMapper mapper, String jeton, String chemin,
            Map<String, Object> requete, String cle) throws Exception {
        var constructeur = post(chemin)
                .header("Authorization", "Bearer " + jeton)
                .contentType(APPLICATION_JSON)
                .content(JeuDonneesJ3.corps(mapper, requete));
        if (cle != null) {
            constructeur.header("Idempotency-Key", cle).header("X-Correlation-Id", cle);
        }
        return mockMvc.perform(constructeur).andReturn();
    }
}
