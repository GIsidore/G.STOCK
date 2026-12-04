package com.gstock.api.commun.erreur;

import org.springframework.http.HttpStatus;

/**
 * Catalogue stable des erreurs API (specification V1.3, section 9).
 * Le code ne se modifie jamais ; seul le message peut être precisé par les details.
 */
public enum CodeErreur {

    // Erreurs transverses
    VALIDATION_ECHEC(HttpStatus.BAD_REQUEST, "Certaines informations sont invalides."),
    REQUETE_INVALIDE(HttpStatus.BAD_REQUEST, "La requête est invalide."),
    SESSION_EXPIREE(HttpStatus.UNAUTHORIZED, "Votre session a expiré. Reconnectez-vous."),
    IDENTIFIANTS_INVALIDES(HttpStatus.UNAUTHORIZED, "L'identifiant ou le mot de passe est incorrect."),
    PERMISSION_REFUSEE(HttpStatus.FORBIDDEN, "Vous n'avez pas le droit d'effectuer cette action."),
    RESSOURCE_INTROUVABLE(HttpStatus.NOT_FOUND, "La ressource demandée n'existe pas."),
    METHODE_NON_AUTORISEE(HttpStatus.METHOD_NOT_ALLOWED, "Cette méthode n'est pas autorisée sur cette ressource."),
    COMPTE_VERROUILLE(HttpStatus.LOCKED, "Compte verrouillé temporairement."),
    CONFLIT_VERSION(HttpStatus.CONFLICT, "Cette fiche a changé. Rechargez avant de modifier."),
    IDEMPOTENCE_CONFLIT(HttpStatus.CONFLICT, "Cette demande ne correspond pas à la précédente."),
    CONFLIT_DONNEES(HttpStatus.CONFLICT, "Cette opération contredit une règle de gestion."),
    TRANSITION_INTERDITE(HttpStatus.CONFLICT, "Cette opération n'est pas possible dans l'état actuel."),
    ERREUR_INTERNE(HttpStatus.INTERNAL_SERVER_ERROR, "Une erreur inattendue s'est produite. Réessayez."),

    // Catalogue métier V1.3
    STOCK_INSUFFISANT(HttpStatus.CONFLICT, "Stock insuffisant : {disponible} disponible."),
    RESERVATION_NON_ACTIVE(HttpStatus.CONFLICT, "La réservation n'est plus active."),
    PRODUIT_DESACTIVE(HttpStatus.UNPROCESSABLE_ENTITY, "Ce produit est désactivé."),
    CODE_BARRES_DUPLIQUE(HttpStatus.CONFLICT, "Ce code est déjà utilisé."),
    PRIX_CHANGE_A_CONFIRMER(HttpStatus.CONFLICT, "Les prix ont changé. Confirmez les nouveaux totaux."),
    REMISE_AU_DELA_DU_PLAFOND(HttpStatus.UNPROCESSABLE_ENTITY, "Remise supérieure à votre plafond. Autorisation requise."),
    VENTE_SOUS_LE_COUT(HttpStatus.UNPROCESSABLE_ENTITY, "Vente sous le coût. Autorisation requise."),
    CLIENT_REQUIS(HttpStatus.UNPROCESSABLE_ENTITY, "Un client identifié est obligatoire."),
    CREDIT_NON_AUTORISE(HttpStatus.CONFLICT, "Aucun plafond de crédit défini pour ce client."),
    CREDIT_PLAFOND_DEPASSE(HttpStatus.CONFLICT, "Le plafond de crédit serait dépassé."),
    ACOMPTE_MINIMUM_NON_ATTEINT(HttpStatus.CONFLICT, "L'acompte minimum n'est pas atteint."),
    QUANTITE_LIVREE_SUPERIEURE_AU_RESTANT(HttpStatus.UNPROCESSABLE_ENTITY, "La quantité dépasse le restant à livrer."),
    QUANTITE_RETOURNEE_NON_ADMISSIBLE(HttpStatus.UNPROCESSABLE_ENTITY, "La quantité retournée dépasse la quantité admissible."),
    AFFECTATION_SUPERIEURE_AU_DISPONIBLE(HttpStatus.UNPROCESSABLE_ENTITY, "Le montant dépasse le disponible."),
    REFERENCE_PAIEMENT_DUPLIQUEE(HttpStatus.CONFLICT, "Cette référence de paiement existe déjà."),
    SESSION_CAISSE_FERMEE(HttpStatus.CONFLICT, "Aucune session de caisse ouverte."),
    AUTORISATION_REQUISE(HttpStatus.FORBIDDEN, "Une autorisation est nécessaire."),
    LIGNE_NON_COUVERTE(HttpStatus.CONFLICT, "Cette ligne n'est plus couverte par du stock."),
    ANNULATION_TOTALE_INTERDITE(HttpStatus.CONFLICT, "Des quantités sont livrées : clôturez le reste ou traitez des retours."),
    CREDIT_CLIENT_INSUFFISANT(HttpStatus.UNPROCESSABLE_ENTITY, "Le crédit disponible est insuffisant."),
    VERIFICATEUR_IDENTIQUE(HttpStatus.FORBIDDEN, "Le vérificateur doit être différent de l'auteur."),
    PAIEMENT_IDENTIQUE_A_CONFIRMER(HttpStatus.CONFLICT, "Un paiement identique existe déjà dans cette session. Confirmer ?"),
    LIVRAISON_AU_DELA_DU_PAYE(HttpStatus.CONFLICT, "La livraison dépasse la valeur payée."),
    REGULARISATION_PLAFOND_DEPASSE(HttpStatus.UNPROCESSABLE_ENTITY, "La quantité dépasse le plafond de régularisation."),
    AUTORISATION_INVALIDE(HttpStatus.FORBIDDEN, "L'autorisation est refusée."),
    AVOIR_SUPERIEUR_A_LA_FACTURE(HttpStatus.UNPROCESSABLE_ENTITY, "L'avoir dépasse le montant restant de la facture.");

    private final HttpStatus statut;
    private final String messageModele;

    CodeErreur(HttpStatus statut, String messageModele) {
        this.statut = statut;
        this.messageModele = messageModele;
    }

    public HttpStatus statut() {
        return statut;
    }

    public String messageModele() {
        return messageModele;
    }

    /** Vrai pour les erreurs de depassement qui admettent une autorisation sur place (RG-SEC-006). */
    public boolean autorisationPossible() {
        return switch (this) {
            case REMISE_AU_DELA_DU_PLAFOND, VENTE_SOUS_LE_COUT, CREDIT_PLAFOND_DEPASSE,
                 CREDIT_CLIENT_INSUFFISANT, REGULARISATION_PLAFOND_DEPASSE,
                 LIVRAISON_AU_DELA_DU_PAYE, SESSION_CAISSE_FERMEE -> true;
            default -> false;
        };
    }
}
