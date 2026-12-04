package com.gstock.api.ventes.dto;

import java.util.UUID;

/** RG-PAI-006 : statut calculé par cumul des paiements ; réductions imputées aux dernières tranches. */
public record TrancheReponse(UUID id, int rang, String dateEcheance, String montant,
                            String montantAjuste, String montantPaye, String restant, String statut) {
}
