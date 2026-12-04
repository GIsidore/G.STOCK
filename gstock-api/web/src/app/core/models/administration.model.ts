/** Lecture seule des données d'administration : le backend reste l'autorité pour les droits. */

export interface UtilisateurAdmin {
  id: string;
  identifiant: string;
  nomComplet: string;
  actif: boolean;
  roles: readonly string[];
  nombreDepots?: number;
  nombreCaisses?: number;
}

export interface RoleAdmin {
  id: string;
  nom: string;
  predefini: boolean;
  permissions: readonly string[];
}

export interface PermissionAdmin {
  code: string;
  description: string;
}

export interface ReferentielAdmin {
  id: string;
  code: string;
  nom: string;
  actif: boolean;
}

export interface ParametreAdmin {
  id: string;
  cle: string;
  valeur: string | null;
  portee: string;
  aFixer: boolean;
  version: number;
  commentaire?: string | null;
}

export interface AuditAdmin {
  id: string;
  action: string;
  typeObjet: string;
  idObjet?: string | null;
  valeurAvant?: string | null;
  valeurApres?: string | null;
  motif?: string | null;
  date: string;
  acteur: string;
}

export interface SauvegardeAdmin {
  nom: string;
  tailleOctets: number;
  modifieLe: string;
}
