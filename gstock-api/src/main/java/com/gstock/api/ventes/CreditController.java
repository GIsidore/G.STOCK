package com.gstock.api.ventes;

import com.gstock.api.ventes.dto.ExpositionReponse;
import com.gstock.api.ventes.dto.TrancheReponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Crédit", description = "Exposition client et échéanciers calculés")
public class CreditController {

    private final ServiceLivraison livraisons;
    private final ServiceEcheancier echeanciers;

    public CreditController(ServiceLivraison livraisons, ServiceEcheancier echeanciers) {
        this.livraisons = livraisons;
        this.echeanciers = echeanciers;
    }

    @GetMapping("/clients/{id}/exposition")
    @PreAuthorize("hasAuthority('CLIENT_GERER')")
    @Operation(summary = "Exposition au crédit d'un client",
            description = "Dus non soldés et soldes initiaux ; avances affichées sans déduction (RG-CRD-002).")
    public ExpositionReponse exposition(@PathVariable UUID id) {
        return new ExpositionReponse(id, livraisons.exposition(id).toPlainString(),
                livraisons.plafond(id).toPlainString(), livraisons.avances(id).toPlainString());
    }

    @GetMapping("/sales/{id}/installments")
    @PreAuthorize("hasAuthority('VENTE_CREER')")
    @Operation(summary = "Échéancier calculé d'une vente",
            description = "Statut par cumul des paiements ; réduction appliquée d'abord aux dernières "
                    + "tranches (RG-PAI-006).")
    public List<TrancheReponse> echeancier(@PathVariable UUID id) {
        return echeanciers.lire(id);
    }
}
