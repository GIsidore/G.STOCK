package com.gstock.api.caisse;

import com.gstock.api.caisse.dto.ClotureCaisseRequete;
import com.gstock.api.caisse.dto.ClotureCaisseReponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Caisse", description = "Sessions de caisse et clôture avec sauvegarde automatique")
public class ClotureCaisseController {

    private final ServiceClotureCaisse service;

    public ClotureCaisseController(ServiceClotureCaisse service) {
        this.service = service;
    }

    @PostMapping("/cash-sessions/close")
    @PreAuthorize("hasAuthority('CAISSE_OUVRIR_CLOTURER')")
    @Operation(summary = "Clôturer une session de caisse",
            description = "Calcul de l'écart et demande de sauvegarde automatique (RG-EXP-001, RG-EXP-006).")
    public ClotureCaisseReponse cloturer(@Valid @RequestBody ClotureCaisseRequete requete) {
        return service.cloturer(requete);
    }
}
