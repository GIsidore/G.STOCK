package com.gstock.api.achats;

import com.gstock.api.achats.dto.AchatRequete;
import com.gstock.api.achats.dto.AchatReponse;
import com.gstock.api.achats.dto.PaiementFournisseurRequete;
import com.gstock.api.achats.dto.PaiementFournisseurReponse;
import com.gstock.api.achats.dto.ReceptionRequete;
import com.gstock.api.achats.dto.ReceptionReponse;
import com.gstock.api.achats.dto.RetourFournisseurRequete;
import com.gstock.api.achats.dto.RetourFournisseurReponse;
import com.gstock.api.commun.idempotence.Idempotent;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Achats", description = "Achats, réceptions, frais d'approche, retours et paiements fournisseurs")
public class AchatController {

    private final ServiceAchat achats;
    private final ServiceRetourFournisseur retours;

    public AchatController(ServiceAchat achats, ServiceRetourFournisseur retours) {
        this.achats = achats;
        this.retours = retours;
    }

    @PostMapping("/purchases")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('ACHAT_GERER')")
    @Operation(summary = "Créer un achat en brouillon", description = "L'UUID v7 est fourni par le client. Aucune écriture de stock à cette étape.")
    public AchatReponse creerAchat(@Valid @RequestBody AchatRequete requete) {
        return achats.creerAchat(requete);
    }

    @PostMapping("/purchases/{achatId}/receptions")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('ACHAT_GERER')")
    @Operation(summary = "Créer une réception en brouillon", description = "Réceptions partielles autorisées ; les frais d'approche sont conservés avec leur mode de répartition.")
    public ReceptionReponse creerReception(@PathVariable UUID achatId,
                                           @Valid @RequestBody ReceptionRequete requete) {
        return achats.creerReception(achatId, requete);
    }

    @PostMapping("/receptions/{id}/validate")
    @Idempotent
    @PreAuthorize("hasAuthority('RECEPTION_VALIDER')")
    @Operation(summary = "Valider une réception", description = "Seule cette opération entre en stock, au coût de revient incluant les frais. Idempotency-Key obligatoire.")
    public ReceptionReponse validerReception(@PathVariable UUID id) {
        return achats.validerReception(id);
    }

    @PostMapping("/purchases/{achatId}/payments")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('ACHAT_GERER')")
    @Operation(summary = "Enregistrer un paiement fournisseur", description = "Règle l'achat sans jamais modifier le stock (RG-ACH-002).")
    public PaiementFournisseurReponse payerFournisseur(@PathVariable UUID achatId,
                                                       @Valid @RequestBody PaiementFournisseurRequete requete) {
        return achats.payerFournisseur(achatId, requete);
    }

    @PostMapping("/supplier-returns")
    @Idempotent
    @PreAuthorize("hasAuthority('RETOUR_CREER')")
    @Operation(summary = "Valider un retour fournisseur", description = "Sortie au CUMP courant et avoir au prix d'achat. Idempotency-Key obligatoire.")
    public RetourFournisseurReponse enregistrerRetour(
            @Valid @RequestBody RetourFournisseurRequete requete) {
        return retours.enregistrer(requete);
    }
}
