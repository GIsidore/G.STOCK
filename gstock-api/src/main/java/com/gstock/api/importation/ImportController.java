package com.gstock.api.importation;

import com.gstock.api.importation.dto.ConfirmationImportReponse;
import com.gstock.api.importation.dto.ImportCreationRequete;
import com.gstock.api.importation.dto.ImportReponse;
import com.gstock.api.importation.dto.SimulationImportReponse;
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
@RequestMapping("/api/v1/imports")
@Tag(name = "Imports", description = "Préparation, simulation obligatoire et exécution journalisée")
public class ImportController {

    private final ServiceImport service;

    public ImportController(ServiceImport service) {
        this.service = service;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('IMPORT_EXECUTER')")
    @Operation(summary = "Préparer un import",
            description = "Conserve l'empreinte et le contenu ; refuse un même fichier deux fois (RG-IMP-005).")
    public ImportReponse preparer(@Valid @RequestBody ImportCreationRequete requete) {
        return service.preparer(requete);
    }

    @PostMapping("/{id}/simulate")
    @PreAuthorize("hasAuthority('IMPORT_EXECUTER')")
    @Operation(summary = "Simuler un import",
            description = "Rapport par ligne sans aucune écriture métier (RG-IMP-001).")
    public SimulationImportReponse simuler(@PathVariable UUID id) {
        return service.simuler(id);
    }

    @PostMapping("/{id}/confirm")
    @PreAuthorize("hasAuthority('IMPORT_EXECUTER')")
    @Operation(summary = "Confirmer un import",
            description = "Lignes valides importées pour les produits, tout ou rien pour les stocks (RG-IMP-002).")
    public ConfirmationImportReponse confirmer(@PathVariable UUID id) {
        return service.confirmer(id);
    }
}
