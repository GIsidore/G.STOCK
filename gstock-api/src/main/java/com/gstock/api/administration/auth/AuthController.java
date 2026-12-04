package com.gstock.api.administration.auth;

import com.gstock.api.administration.auth.dto.ConnexionRequete;
import com.gstock.api.administration.auth.dto.ConnexionReponse;
import com.gstock.api.administration.auth.dto.UtilisateurCourantReponse;
import com.gstock.api.administration.securite.UtilisateurConnecte;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
@Tag(name = "Authentification", description = "Connexion, déconnexion et identité courante")
public class AuthController {

    private final ServiceAuthentification service;

    public AuthController(ServiceAuthentification service) {
        this.service = service;
    }

    @PostMapping("/login")
    @Operation(summary = "Se connecter",
            description = "Renvoie un jeton opaque à présenter dans Authorization: Bearer. Le jeton n'est stocké que haché.")
    public ResponseEntity<ConnexionReponse> connexion(@Valid @RequestBody ConnexionRequete requete) {
        return ResponseEntity.ok(service.connexion(requete));
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Se déconnecter", description = "Révoque immédiatement le jeton courant.")
    public void deconnexion(@RequestHeader(value = "Authorization", required = false) String autorisation) {
        service.deconnexion(autorisation);
    }

    @GetMapping("/me")
    @Operation(summary = "Identité courante", description = "Renvoie l'utilisateur, ses rôles et ses permissions effectives.")
    public UtilisateurCourantReponse moi(@AuthenticationPrincipal UtilisateurConnecte utilisateur) {
        return service.moi(utilisateur);
    }
}
