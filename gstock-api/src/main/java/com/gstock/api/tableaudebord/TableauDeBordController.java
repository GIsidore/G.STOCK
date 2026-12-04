package com.gstock.api.tableaudebord;

import com.gstock.api.administration.securite.UtilisateurConnecte;
import com.gstock.api.tableaudebord.dto.GraphiquesTableauDeBord;
import com.gstock.api.tableaudebord.dto.ResumeTableauDeBord;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Indicateurs du tableau de bord, calculés par le backend et filtrés par périmètre. */
@RestController
@RequestMapping("/api/v1/dashboard")
@Tag(name = "Tableau de bord", description = "Indicateurs calculés côté serveur selon les droits et périmètres")
public class TableauDeBordController {

    private final ServiceTableauDeBord service;

    public TableauDeBordController(ServiceTableauDeBord service) {
        this.service = service;
    }

    @GetMapping("/summary")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Résumé d'activité",
            description = "Ventes, stock, créances et alertes ; les champs non autorisés sont absents de la réponse.")
    public ResumeTableauDeBord resume(@AuthenticationPrincipal UtilisateurConnecte utilisateur) {
        return service.resume(utilisateur);
    }

    @GetMapping("/charts")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Données des diagrammes",
            description = "Séries temporelles et répartitions calculées côté serveur selon les droits et périmètres.")
    public GraphiquesTableauDeBord graphiques(@AuthenticationPrincipal UtilisateurConnecte utilisateur) {
        return service.graphiques(utilisateur);
    }
}
