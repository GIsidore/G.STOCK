package com.gstock.api.stock;

import com.gstock.api.commun.idempotence.Idempotent;
import com.gstock.api.stock.dto.DesaffectationRequete;
import com.gstock.api.stock.dto.DesaffectationReponse;
import com.gstock.api.stock.dto.MouvementStockRequete;
import com.gstock.api.stock.dto.MouvementStockReponse;
import com.gstock.api.stock.dto.RegularisationRequete;
import com.gstock.api.stock.dto.RegularisationReponse;
import com.gstock.api.stock.dto.StockReponse;
import com.gstock.api.stock.dto.TransfertRequete;
import com.gstock.api.stock.dto.TransfertReponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Stock", description = "Depots, movements, transferts et inventaires")
public class StockController {

    private final ServiceStock stock;
    private final ServiceTransfertStock transferts;
    private final ServiceRegularisation regularisations;
    private final ServiceDesaffectation desaffectations;

    public StockController(ServiceStock stock, ServiceTransfertStock transferts,
                           ServiceRegularisation regularisations,
                           ServiceDesaffectation desaffectations) {
        this.stock = stock;
        this.transferts = transferts;
        this.regularisations = regularisations;
        this.desaffectations = desaffectations;
    }

    @GetMapping("/stock")
    @PreAuthorize("hasAuthority('STOCK_LIRE')")
    @Operation(summary = "Lire un stock",
            description = "Disponible = physique − réservé − en contrôle − bloqué.")
    public StockReponse lireStock(@RequestParam UUID produitId, @RequestParam UUID depotId) {
        return stock.lire(produitId, depotId);
    }

    @PostMapping("/stock-movements")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('STOCK_MOUVEMENT')")
    @Operation(summary = "Enregistrer un mouvement de stock",
            description = "La projection est mise à jour dans la même transaction que le mouvement source.")
    public MouvementStockReponse enregistrerMouvement(@Valid @RequestBody MouvementStockRequete requete) {
        return stock.enregistrer(requete);
    }

    @PostMapping("/stock-transfers")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('STOCK_MOUVEMENT')")
    @Operation(summary = "Créer un transfert en brouillon",
            description = "Le numéro est attribué à la validation. L'identifiant UUID v7 vient du client.")
    public TransfertReponse creerTransfert(@Valid @RequestBody TransfertRequete requete) {
        return transferts.creer(requete);
    }

    @PostMapping("/stock-transfers/{id}/validate")
    @Idempotent
    @PreAuthorize("hasAuthority('STOCK_MOUVEMENT')")
    @Operation(summary = "Valider un transfert",
            description = "Sortie source et entrée cible atomiques au CUMP source. "
                    + "Idempotency-Key obligatoire.")
    public TransfertReponse validerTransfert(@PathVariable UUID id) {
        return transferts.valider(id);
    }

    @PostMapping("/stock/regularisations")
    @Idempotent
    @PreAuthorize("hasAuthority('STOCK_CORRIGER')")
    @Operation(summary = "Régulariser un stock sous-estimé",
            description = "Correction puis sortie atomiques, avec autorisation sur place d'un "
                    + "approbateur distinct. Idempotency-Key obligatoire (RG-STK-004).")
    public RegularisationReponse regulariser(@Valid @RequestBody RegularisationRequete requete) {
        return regularisations.corrigerEtSortir(requete);
    }

    @PostMapping("/stock/reservations/{id}/deallocate")
    @Idempotent
    @PreAuthorize("hasAuthority('STOCK_DESAFFECTER')")
    @Operation(summary = "Désaffecter une réservation",
            description = "La ligne passe À_APPROVISIONNER et la réservation est tracée avant tout "
                    + "ajustement négatif (RG-STK-014). Idempotency-Key obligatoire.")
    public DesaffectationReponse desaffecter(@PathVariable UUID id,
                                             @Valid @RequestBody DesaffectationRequete requete) {
        return desaffectations.desaffecter(id, requete);
    }
}
