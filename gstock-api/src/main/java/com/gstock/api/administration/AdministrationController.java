package com.gstock.api.administration;

import com.gstock.api.administration.dto.AuditReponse;
import com.gstock.api.administration.dto.PermissionReponse;
import com.gstock.api.administration.dto.ParametreModification;
import com.gstock.api.administration.dto.ParametreReponse;
import com.gstock.api.administration.dto.ReferentielAdmin;
import com.gstock.api.administration.dto.RoleReponse;
import com.gstock.api.administration.dto.SauvegardeReponse;
import com.gstock.api.administration.dto.UtilisateurRequete;
import com.gstock.api.administration.dto.UtilisateurReponse;
import com.gstock.api.administration.securite.UtilisateurConnecte;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Endpoints d'administration : chaque opération porte la permission minimale requise. */
@RestController
@RequestMapping("/api/v1/admin")
@Tag(name = "Administration", description = "Utilisateurs, rôles, paramètres historisés, audit et sauvegardes")
public class AdministrationController {

    private final ServiceAdministration service;

    public AdministrationController(ServiceAdministration service) {
        this.service = service;
    }

    @GetMapping("/users")
    @PreAuthorize("hasAuthority('UTILISATEUR_GERER')")
    @Operation(summary = "Lister les utilisateurs", description = "Aucun mot de passe ni hash n'est renvoyé.")
    public List<UtilisateurReponse> utilisateurs() {
        return service.utilisateurs();
    }

    @PostMapping("/users")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('UTILISATEUR_GERER')")
    @Operation(summary = "Créer un utilisateur",
            description = "UUID v7 client, rôles et périmètres existants, mot de passe haché côté serveur.")
    public UtilisateurReponse creerUtilisateur(@Valid @RequestBody UtilisateurRequete requete,
            @AuthenticationPrincipal UtilisateurConnecte acteur) {
        return service.creerUtilisateur(requete, acteur);
    }

    @GetMapping("/roles")
    @PreAuthorize("hasAuthority('ROLE_GERER')")
    @Operation(summary = "Lister les rôles et leurs permissions")
    public List<RoleReponse> roles() {
        return service.roles();
    }

    @GetMapping("/permissions")
    @PreAuthorize("hasAuthority('ROLE_GERER')")
    @Operation(summary = "Lister le catalogue des permissions")
    public List<PermissionReponse> permissions() {
        return service.permissions();
    }

    @GetMapping("/depots")
    @PreAuthorize("hasAuthority('UTILISATEUR_GERER')")
    @Operation(summary = "Lister les dépôts attribuables",
            description = "Périmètres lus au serveur ; aucune liste n'est codée dans le navigateur.")
    public List<ReferentielAdmin> depots() {
        return service.depots();
    }

    @GetMapping("/caisses")
    @PreAuthorize("hasAuthority('UTILISATEUR_GERER')")
    @Operation(summary = "Lister les caisses attribuables")
    public List<ReferentielAdmin> caisses() {
        return service.caisses();
    }

    @GetMapping("/parameters")
    @PreAuthorize("hasAuthority('PARAMETRE_MODIFIER')")
    @Operation(summary = "Lister les paramètres historisés",
            description = "Les valeurs marquées aFixer restent à valider avec le pilote.")
    public List<ParametreReponse> parametres() {
        return service.parametres();
    }

    @PutMapping("/parameters/{id}")
    @PreAuthorize("hasAuthority('PARAMETRE_MODIFIER')")
    @Operation(summary = "Modifier un paramètre",
            description = "Ancienne valeur, nouvelle valeur, auteur, date et motif conservés dans l'historique.")
    public ParametreReponse modifierParametre(@PathVariable UUID id,
            @Valid @RequestBody ParametreModification requete,
            @AuthenticationPrincipal UtilisateurConnecte acteur) {
        return service.modifierParametre(id, requete, acteur);
    }

    @GetMapping("/audit-log")
    @PreAuthorize("hasAuthority('AUDIT_LIRE')")
    @Operation(summary = "Consulter le journal d'audit métier")
    public List<AuditReponse> journal() {
        return service.journal();
    }

    @GetMapping("/backups")
    @PreAuthorize("hasAuthority('SAUVEGARDE_GERER')")
    @Operation(summary = "Lister les sauvegardes détectées",
            description = "Lecture seule : le déclenchement reste une opération d'exploitation.")
    public List<SauvegardeReponse> sauvegardes() {
        return service.sauvegardes();
    }
}
