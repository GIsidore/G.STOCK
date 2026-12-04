package com.gstock.api.referentiels;

import com.gstock.api.referentiels.dto.ClientRequete;
import com.gstock.api.referentiels.dto.ClientReponse;
import com.gstock.api.referentiels.dto.FournisseurRequete;
import com.gstock.api.referentiels.dto.FournisseurReponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Création des fiches nécessaires aux ventes et aux approvisionnements. */
@RestController
@RequestMapping("/api/v1")
@Tag(name = "Référentiels", description = "Création des clients et fournisseurs utilisables dans les documents")
public class ReferentielController {

    private final ServiceReferentiel service;

    public ReferentielController(ServiceReferentiel service) {
        this.service = service;
    }

    @PostMapping("/suppliers")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('ACHAT_GERER')")
    @Operation(summary = "Créer un fournisseur",
            description = "L'UUID v7 et le code unique viennent du client (RG-GEN-013). "
                    + "La modification d'une fiche ne réécrit aucun document historique (RG-ACH-007).")
    public FournisseurReponse creerFournisseur(@Valid @RequestBody FournisseurRequete requete) {
        return service.creerFournisseur(requete);
    }

    @PostMapping("/clients")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('CLIENT_GERER')")
    @Operation(summary = "Créer un client",
            description = "Plafond facultatif, délai dans les paliers du modèle, catégorieCommercialeId "
                    + "lue au serveur. Aucune valeur métier n'est inventée par le navigateur.")
    public ClientReponse creerClient(@Valid @RequestBody ClientRequete requete) {
        return service.creerClient(requete);
    }
}
