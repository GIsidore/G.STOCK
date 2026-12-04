package com.gstock.api.remboursements;

import com.gstock.api.commun.idempotence.Idempotent;
import com.gstock.api.remboursements.dto.RemboursementRequete;
import com.gstock.api.remboursements.dto.RemboursementReponse;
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

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Remboursements", description = "Décaissements adossés à un crédit client")
public class RemboursementController {

    private final ServiceRemboursement service;

    public RemboursementController(ServiceRemboursement service) {
        this.service = service;
    }

    @PostMapping("/refunds")
    @ResponseStatus(HttpStatus.CREATED)
    @Idempotent
    @PreAuthorize("hasAuthority('REMBOURSEMENT_REALISER')")
    @Operation(summary = "Réaliser un remboursement",
            description = "Consomme un crédit client, jamais la caisse d'une session clôturée "
                    + "(RG-PAI-011, RG-RET-009, RG-CAI-007).")
    public RemboursementReponse rembourser(@Valid @RequestBody RemboursementRequete requete) {
        return service.enregistrer(requete);
    }
}
