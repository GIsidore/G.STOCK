package com.gstock.api.ventes;

import com.gstock.api.commun.idempotence.Idempotent;
import com.gstock.api.ventes.dto.LivraisonRequete;
import com.gstock.api.ventes.dto.LivraisonReponse;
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
@Tag(name = "Livraisons", description = "Bons de livraison et sortie de stock")
public class LivraisonController {

    private final ServiceLivraison service;

    public LivraisonController(ServiceLivraison service) {
        this.service = service;
    }

    @PostMapping("/deliveries")
    @ResponseStatus(HttpStatus.CREATED)
    @Idempotent
    @PreAuthorize("hasAuthority('LIVRAISON_GERER')")
    @Operation(summary = "Enregistrer une livraison",
            description = "Sortie de stock, libération de la réservation et contrôle de crédit ; "
                    + "dérogation possible avec approbateur distinct et motivé (RG-LIV-004).")
    public LivraisonReponse livrer(@Valid @RequestBody LivraisonRequete requete) {
        return service.livrer(requete);
    }
}
