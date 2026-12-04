package com.gstock.api.lecture;

import com.gstock.api.administration.securite.UtilisateurConnecte;
import com.gstock.api.lecture.dto.AchatListe;
import com.gstock.api.lecture.dto.CategorieCommercialeListe;
import com.gstock.api.lecture.dto.CategorieListe;
import com.gstock.api.lecture.dto.ClientListe;
import com.gstock.api.lecture.dto.DepotListe;
import com.gstock.api.lecture.dto.FournisseurListe;
import com.gstock.api.lecture.dto.LigneAchatListe;
import com.gstock.api.lecture.dto.LigneVenteListe;
import com.gstock.api.lecture.dto.ModePaiementListe;
import com.gstock.api.lecture.dto.ProduitListe;
import com.gstock.api.lecture.dto.SessionCaisseListe;
import com.gstock.api.lecture.dto.UniteListe;
import com.gstock.api.lecture.dto.VenteListe;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Lecture", description = "Références et listes nécessaires aux écrans, en français")
public class LectureController {

    private final ServiceLecture service;

    public LectureController(ServiceLecture service) {
        this.service = service;
    }

    @GetMapping("/products")
    @PreAuthorize("hasAuthority('CATALOGUE_LIRE')")
    @Operation(summary = "Lister les produits actifs", description = "Lecture seule, Catalogue (RG-CAT).")
    public List<ProduitListe> produits() {
        return service.produits();
    }

    @GetMapping("/clients")
    @PreAuthorize("hasAuthority('CLIENT_GERER')")
    @Operation(summary = "Lister les clients actifs", description = "Lecture seule pour les formulaires.")
    public List<ClientListe> clients() {
        return service.clients();
    }

    @GetMapping("/product-categories")
    @PreAuthorize("hasAuthority('CATALOGUE_LIRE')")
    @Operation(summary = "Lister les catégories produit", description = "Lecture seule pour le formulaire de création.")
    public List<CategorieListe> categoriesProduit() {
        return service.categoriesProduit();
    }

    @GetMapping("/measurement-units")
    @PreAuthorize("hasAuthority('CATALOGUE_LIRE')")
    @Operation(summary = "Lister les unités de mesure", description = "Lecture seule pour le formulaire de création.")
    public List<UniteListe> unitesMesure() {
        return service.unitesMesure();
    }

    @GetMapping("/commercial-categories")
    @PreAuthorize("hasAuthority('CLIENT_GERER')")
    @Operation(summary = "Lister les catégories commerciales", description = "Lecture seule pour la création d'un client.")
    public List<CategorieCommercialeListe> categoriesCommerciales() {
        return service.categoriesCommerciales();
    }

    @GetMapping("/depots")
    @PreAuthorize("hasAuthority('STOCK_LIRE')")
    @Operation(summary = "Lister les dépôts", description = "Lecture seule pour les formulaires.")
    public List<DepotListe> depots() {
        return service.depots();
    }

    @GetMapping("/suppliers")
    @PreAuthorize("hasAuthority('ACHAT_GERER')")
    @Operation(summary = "Lister les fournisseurs actifs", description = "Lecture seule pour les achats.")
    public List<FournisseurListe> fournisseurs() {
        return service.fournisseurs();
    }

    @GetMapping("/payment-methods")
    @PreAuthorize("hasAuthority('PAIEMENT_ENCAISSER')")
    @Operation(summary = "Lister les modes de paiement", description = "Lecture seule pour les encaissements.")
    public List<ModePaiementListe> modesPaiement() {
        return service.modesPaiement();
    }

    @GetMapping("/purchases")
    @PreAuthorize("hasAuthority('ACHAT_GERER')")
    @Operation(summary = "Lister les achats", description = "Lecture seule ; aucun effet sur le stock.")
    public List<AchatListe> achats() {
        return service.achats();
    }

    @GetMapping("/purchases/{id}/lines")
    @PreAuthorize("hasAuthority('ACHAT_GERER')")
    @Operation(summary = "Lister les lignes d'un achat", description = "Identifiants réels pour la réception.")
    public List<LigneAchatListe> lignesAchat(@PathVariable UUID id) {
        return service.lignesAchat(id);
    }

    @GetMapping("/sales")
    @PreAuthorize("hasAuthority('VENTE_CREER')")
    @Operation(summary = "Lister les ventes",
            description = "Limité au périmètre de dépôts de l'utilisateur (RG-SEC-003).")
    public List<VenteListe> ventes() {
        return service.ventes(utilisateur());
    }

    @GetMapping("/sales/{id}/lines")
    @PreAuthorize("hasAuthority('VENTE_CREER')")
    @Operation(summary = "Lister les lignes facturées d'une vente",
            description = "Limité au périmètre de dépôts de l'utilisateur (RG-SEC-003).")
    public List<LigneVenteListe> lignesVente(@PathVariable UUID id) {
        return service.lignesVente(id, utilisateur());
    }

    @GetMapping("/cash-sessions/active")
    @PreAuthorize("hasAuthority('CAISSE_OUVRIR_CLOTURER')")
    @Operation(summary = "Lister les sessions de caisse ouvertes",
            description = "Limité au périmètre de caisses de l'utilisateur (RG-SEC-003).")
    public List<SessionCaisseListe> sessionsCaisse() {
        return service.sessionsCaisse(utilisateur());
    }

    private UtilisateurConnecte utilisateur() {
        Object principal = SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        if (!(principal instanceof UtilisateurConnecte utilisateur)) {
            throw new IllegalStateException("Identité authentifiée indisponible.");
        }
        return utilisateur;
    }
}
