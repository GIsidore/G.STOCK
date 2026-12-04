/** Traduction du contrat d'erreur unique du backend : { code, message, correlationId, details }. */

export interface ChampInvalide {
  champ: string;
  message: string;
}

interface CorpsErreur {
  code?: unknown;
  message?: unknown;
  correlationId?: unknown;
  details?: unknown;
}

const MESSAGE_GENERIQUE = 'Une erreur est survenue. Réessayez.';

const MESSAGES_PAR_STATUT: Record<number, string> = {
  0: 'Le serveur est indisponible. Vérifiez la connexion au réseau.',
  400: 'Les informations envoyées sont invalides.',
  401: 'Votre session a expiré. Reconnectez-vous.',
  403: "Vous n'avez pas le droit d'effectuer cette action.",
  404: "La ressource demandée n'existe pas.",
  409: 'Cette opération contredit une règle de gestion.',
  422: 'Certaines informations sont invalides.',
  423: 'Compte verrouillé temporairement.',
  500: MESSAGE_GENERIQUE,
  503: 'Le service est momentanément indisponible. Réessayez dans un instant.',
};

/** Erreur technique stable, sans stack trace ni détail SQL. */
export class ApiError extends Error {
  constructor(
    readonly statut: number,
    readonly code: string,
    message: string,
    readonly correlationId: string | null = null,
    readonly champs: readonly ChampInvalide[] = [],
    readonly details: Readonly<Record<string, unknown>> = {},
  ) {
    super(message || MESSAGES_PAR_STATUT[statut] || MESSAGE_GENERIQUE);
    this.name = 'ApiError';
  }
}

export function estApiError(erreur: unknown): erreur is ApiError {
  return erreur instanceof ApiError;
}

function enChamps(valeur: unknown): readonly ChampInvalide[] {
  if (!Array.isArray(valeur)) {
    return [];
  }
  return valeur
    .filter(
      (entree): entree is ChampInvalide =>
        !!entree && typeof entree === 'object' && typeof entree['champ'] === 'string',
    )
    .map((entree) => ({ champ: entree.champ, message: String(entree.message ?? 'Valeur invalide.') }));
}

export function normaliserErreur(statut: number, corps: unknown): ApiError {
  const donnees = (corps && typeof corps === 'object' ? corps : {}) as CorpsErreur;
  const details =
    donnees.details && typeof donnees.details === 'object'
      ? (donnees.details as Record<string, unknown>)
      : {};
  return new ApiError(
    statut,
    typeof donnees.code === 'string' && donnees.code ? donnees.code : `HTTP_${statut}`,
    typeof donnees.message === 'string' ? donnees.message : MESSAGES_PAR_STATUT[statut] ?? MESSAGE_GENERIQUE,
    typeof donnees.correlationId === 'string' ? donnees.correlationId : null,
    enChamps(details['champs']),
    details,
  );
}

/** Message présentable à l'utilisateur : jamais de code technique brut ni de pile d'appel. */
export function messageMetier(erreur: unknown): string {
  if (estApiError(erreur)) {
    return erreur.message;
  }
  if (erreur instanceof Error && erreur.message) {
    return erreur.message;
  }
  return MESSAGE_GENERIQUE;
}

/** Conseil complémentaire pour les dépassements où une autorisation sur place est prévue (RG-SEC-006). */
export function conseilAutorisation(erreur: unknown): string | null {
  if (!estApiError(erreur) || erreur.details['autorisationPossible'] !== true) {
    return null;
  }
  return 'Une autorisation sur place peut être demandée dans le formulaire.';
}

export function estVerrouillage(erreur: unknown): boolean {
  return estApiError(erreur) && (erreur.code === 'COMPTE_VERROUILLE' || erreur.statut === 423);
}
