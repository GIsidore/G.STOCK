package com.gstock.api.retours;

import com.gstock.api.commun.idempotence.Idempotent;
import com.gstock.api.retours.dto.RetourRequete;
import com.gstock.api.retours.dto.RetourReponse;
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
@Tag(name = "Retours clients", description = "Contrôle, avoir, réduction de créance et crédit client")
public class RetourController {

    private final ServiceRetour service;

    public RetourController(ServiceRetour service) {
        this.service = service;
    }

    @PostMapping("/returns")
    @ResponseStatus(HttpStatus.CREATED)
    @Idempotent
    @PreAuthorize("hasAuthority('RETOUR_CREER')")
    @Operation(summary = "Accepter un retour client",
            description = "Valeur au net facturé, entrée en contrôle, ajustement de créance, "
                    + "crédit client et avoir AVR (RG-RET-002 à RG-RET-006).")
    public RetourReponse enregistrer(@Valid @RequestBody RetourRequete requete) {
        return service.enregistrer(requete);
    }
}
