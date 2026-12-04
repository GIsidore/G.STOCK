package com.gstock.api.ventes;

import com.gstock.api.commun.idempotence.Idempotent;
import com.gstock.api.ventes.dto.FactureImpressionReponse;
import com.gstock.api.ventes.dto.VenteCreationRequete;
import com.gstock.api.ventes.dto.VenteCreationReponse;
import com.gstock.api.ventes.dto.VenteValidationReponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Ventes", description = "Devis, ventes, réservations, livraisons et factures")
public class VenteController {

    private final ServiceVente service;
    private final ServiceCreationVente creation;
    private final ServiceFacture factures;

    public VenteController(ServiceVente service, ServiceCreationVente creation, ServiceFacture factures) {
        this.service = service;
        this.creation = creation;
        this.factures = factures;
    }

    @PostMapping("/sales")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('VENTE_CREER')")
    @Operation(summary = "Créer une vente en brouillon",
            description = "Au-delà du plafond de remise du rôle, un bloc d'autorisation sur place "
                    + "doit accompagner cette requête ; il n'a de valeur que pour elle (RG-VTE-006, RG-SEC-013).")
    public VenteCreationReponse creerVente(@Valid @RequestBody VenteCreationRequete requete) {
        return creation.creer(requete);
    }

    @PostMapping("/sales/{id}/validate")
    @Idempotent
    @PreAuthorize("hasAuthority('VENTE_CREER')")
    @Operation(summary = "Valider une vente",
            description = "Réserve le stock de chaque ligne et émet la facture. "
                    + "Aucune sortie de stock n'a lieu à cette étape (D-02). "
                    + "Idempotency-Key obligatoire (RG-GEN-006).")
    public VenteValidationReponse validerVente(@PathVariable UUID id) {
        return service.valider(id);
    }

    @GetMapping("/invoices/{numero}/print")
    @PreAuthorize("hasAuthority('FACTURE_LIRE')")
    @Operation(summary = "Imprimer une facture",
            description = "Premier tirage original, suivants marqués DUPLICATA et journalisés (RG-FAC-004).")
    public FactureImpressionReponse imprimerFacture(@PathVariable String numero) {
        return factures.imprimer(numero);
    }
}
