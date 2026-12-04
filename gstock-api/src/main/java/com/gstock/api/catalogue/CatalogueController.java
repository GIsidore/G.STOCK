package com.gstock.api.catalogue;

import com.gstock.api.catalogue.dto.ProduitRequete;
import com.gstock.api.catalogue.dto.ProduitReponse;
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
@Tag(name = "Catalogue", description = "Produits, unites, conditionnements, tarifs et codes-barres")
public class CatalogueController {

    private final ServiceCatalogue service;

    public CatalogueController(ServiceCatalogue service) {
        this.service = service;
    }

    @PostMapping("/products")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('CATALOGUE_GERER')")
    @Operation(summary = "Creer un produit",
            description = "L'identifiant UUID v7 et le code unique sont fournis par le client. "
                    + "Un produit SERVICE ne portera jamais de stock.")
    public ProduitReponse creerProduit(@Valid @RequestBody ProduitRequete requete) {
        return service.creer(requete);
    }
}
