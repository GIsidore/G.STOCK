package com.gstock.api.impression;

import com.gstock.api.impression.dto.DocumentImpressionReponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Impressions", description = "Tirages des documents de gestion non fiscaux")
public class ImpressionController {

    private final ServiceImpression service;

    public ImpressionController(ServiceImpression service) {
        this.service = service;
    }

    @GetMapping("/deliveries/{numero}/print")
    @PreAuthorize("hasAuthority('LIVRAISON_GERER')")
    @Operation(summary = "Imprimer un bon de livraison",
            description = "Original au premier tirage, duplicata ensuite, avec mention non fiscale (RG-FAC-004).")
    public DocumentImpressionReponse imprimerLivraison(@PathVariable String numero) {
        return service.imprimerLivraison(numero);
    }

    @GetMapping("/returns/{numero}/print")
    @PreAuthorize("hasAuthority('RETOUR_CREER')")
    @Operation(summary = "Imprimer un retour client",
            description = "Original au premier tirage, duplicata ensuite, avec mention non fiscale (RG-FAC-004).")
    public DocumentImpressionReponse imprimerRetour(@PathVariable String numero) {
        return service.imprimerRetour(numero);
    }
}
