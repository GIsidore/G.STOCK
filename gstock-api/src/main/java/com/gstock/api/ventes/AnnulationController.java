package com.gstock.api.ventes;

import com.gstock.api.commun.idempotence.Idempotent;
import com.gstock.api.ventes.dto.AnnulationRequete;
import com.gstock.api.ventes.dto.AnnulationReponse;
import com.gstock.api.ventes.dto.ClotureRequete;
import com.gstock.api.ventes.dto.ClotureReponse;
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
@RequestMapping("/api/v1/sales")
@Tag(name = "Annulations et clôtures", description = "Annulation motivée et clôture du reste à livrer")
public class AnnulationController {

    private final ServiceAnnulation service;

    public AnnulationController(ServiceAnnulation service) {
        this.service = service;
    }

    @PostMapping("/{id}/cancel")
    @Idempotent
    @PreAuthorize("hasAuthority('VENTE_ANNULER')")
    @Operation(summary = "Annuler une vente validée",
            description = "Interdit si le livré net est positif ; libère les réservations, émet un avoir "
                    + "et rembourse dans la session ouverte (RG-VTE-011 et RG-VTE-012).")
    public AnnulationReponse annuler(@PathVariable UUID id, @Valid @RequestBody AnnulationRequete requete) {
        return service.annuler(id, requete);
    }

    @PostMapping("/{id}/close-remainder")
    @ResponseStatus(HttpStatus.CREATED)
    @Idempotent
    @PreAuthorize("hasAuthority('LIVRAISON_CLOTURER_RESTE')")
    @Operation(summary = "Clôturer le reste à livrer",
            description = "Opération autorisée et motivée qui libère la réservation résiduelle, "
                    + "réduit la créance et émet l'avoir (RG-LIV-009).")
    public ClotureReponse cloturer(@PathVariable UUID id, @Valid @RequestBody ClotureRequete requete) {
        return service.cloturer(id, requete);
    }
}
