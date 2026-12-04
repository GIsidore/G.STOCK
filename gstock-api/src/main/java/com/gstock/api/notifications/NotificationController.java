package com.gstock.api.notifications;

import com.gstock.api.notifications.dto.NotificationReponse;
import com.gstock.api.notifications.dto.TraitementNotificationRequete;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/notifications")
@Tag(name = "Alertes internes", description = "Centre d'alertes local, lecture et traitement distincts")
public class NotificationController {

    private final ServiceNotification service;

    public NotificationController(ServiceNotification service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Lister les alertes du périmètre",
            description = "Génère les alertes dues puis renvoie les alertes non expirées du destinataire (RG-NOT).")
    public List<NotificationReponse> lister() {
        return service.lister();
    }

    @PostMapping("/{id}/read")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Marquer une alerte comme lue", description = "La lecture ne résout pas l'alerte (RG-NOT-006).")
    public NotificationReponse marquerLue(@PathVariable UUID id) {
        return service.marquerLue(id);
    }

    @PostMapping("/{id}/traiter")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Traiter une alerte", description = "Clôture motivée et traçable d'une alerte critique (RG-NOT-004).")
    public NotificationReponse traiter(@PathVariable UUID id,
            @Valid @RequestBody TraitementNotificationRequete requete) {
        return service.traiter(id, requete.motif());
    }
}
