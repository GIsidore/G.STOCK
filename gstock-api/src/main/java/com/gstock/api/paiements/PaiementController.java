package com.gstock.api.paiements;

import com.gstock.api.commun.idempotence.Idempotent;
import com.gstock.api.paiements.dto.PaiementRequete;
import com.gstock.api.paiements.dto.PaiementReponse;
import com.gstock.api.paiements.dto.VerificationRequete;
import com.gstock.api.paiements.dto.VerificationReponse;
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
@Tag(name = "Paiements", description = "Encaissements, affectations, avances clients et vérification mobile money")
public class PaiementController {

    private final ServicePaiement service;

    public PaiementController(ServicePaiement service) {
        this.service = service;
    }

    @PostMapping("/payments")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('PAIEMENT_ENCAISSER')")
    @Operation(summary = "Enregistrer un encaissement",
            description = "Affectation au dû désigné, excédent en avance client et opération de caisse "
                    + "pour les espèces (RG-PAI-004, RG-PAI-008, RG-CAI-002).")
    public PaiementReponse enregistrer(@Valid @RequestBody PaiementRequete requete) {
        return service.enregistrer(requete);
    }

    @PostMapping("/payments/{id}/verify")
    @Idempotent
    @PreAuthorize("hasAuthority('PAIEMENT_VERIFIER')")
    @Operation(summary = "Vérifier un paiement non espèces",
            description = "Le vérificateur doit être différent du saisisseur (RG-PAI-014).")
    public VerificationReponse verifier(@PathVariable UUID id, @Valid @RequestBody VerificationRequete requete) {
        return service.verifier(id, requete);
    }
}
