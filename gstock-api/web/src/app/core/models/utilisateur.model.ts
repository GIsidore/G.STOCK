/** Formes renvoyées par POST /api/v1/auth/login et GET /api/v1/auth/me. */

export interface UtilisateurCourant {
  id: string;
  identifiant: string;
  nomComplet: string;
  roles: readonly string[];
  permissions: readonly string[];
}

export interface ConnexionReponse {
  jeton: string;
  type: string;
  expireDansMinutes: number;
  utilisateur: UtilisateurCourant;
}

export interface ConnexionRequete {
  identifiant: string;
  motDePasse: string;
}
