/** Réponse de /api/v1/dashboard/summary : les champs absents ne sont pas autorisés pour le compte. */
export interface ResumeTableauDeBord {
  ventesAujourdhui?: number;
  ventesMois?: number;
  chiffreAffairesMois?: string;
  valeurStock?: string;
  creancesRestantes?: string;
  paiementsAVerifier?: number;
  livraisonsEnAttente?: number;
  alertesStock?: number;
}

/** Un point de diagramme : la valeur reste une chaîne exacte transmise par le backend. */
export interface PointGraphique {
  libelle: string;
  valeur: string;
}

/** Réponse de /api/v1/dashboard/charts : une série absente signifie « non autorisée ». */
export interface GraphiquesTableauDeBord {
  ventesParJour?: PointGraphique[];
  stockParDepot?: PointGraphique[];
}
