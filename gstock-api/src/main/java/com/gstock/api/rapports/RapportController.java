package com.gstock.api.rapports;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/reports")
@Tag(name = "Rapports", description = "Exports limités au périmètre et journalisés")
public class RapportController {

    private final ServiceRapport service;

    public RapportController(ServiceRapport service) {
        this.service = service;
    }

    @GetMapping("/ventes/export")
    @PreAuthorize("hasAuthority('RAPPORT_LIRE') and hasAuthority('EXPORT_SENSIBLE')")
    @Operation(summary = "Exporter les ventes en CSV",
            description = "Limite les lignes aux dépôts du périmètre et trace l'export (RG-REP-003, RG-SEC-011).")
    public ResponseEntity<String> exporterVentes(@RequestParam(defaultValue = "csv") String format) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"ventes.csv\"")
                .contentType(MediaType.parseMediaType("text/csv;charset=UTF-8"))
                .body(service.exporterVentes(format));
    }
}
