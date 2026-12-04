package com.gstock.api.achats.dto;

import java.util.UUID;

/** Resultat d'un retour fournisseur, avec le montant de l'avoir emis au prix d'achat. */
public record RetourFournisseurReponse(UUID id, String numero, String statut, String montantAvoir) {
}
