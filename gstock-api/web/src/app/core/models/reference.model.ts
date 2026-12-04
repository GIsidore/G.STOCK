export interface Produit {
  id: string;
  code: string;
  nom: string;
  type: 'STOCKABLE' | 'SERVICE';
  prixStandard: number;
  actif: boolean;
}

export interface Client {
  id: string;
  code: string;
  nom: string;
  plafondCredit: number | null;
}

export interface CategorieProduit {
  id: string;
  nom: string;
}

export interface UniteMesure {
  id: string;
  code: string;
  libelle: string;
  precisionDecimales: number;
}

export interface CategorieCommerciale {
  id: string;
  nom: string;
}

export interface ProduitCree {
  id: string;
  code: string;
  nom: string;
  type: string;
  prixStandard: string;
  actif: boolean;
}

export interface FournisseurCree {
  id: string;
  code: string;
  nom: string;
  telephone: string | null;
  actif: boolean;
}

export interface ClientCree {
  id: string;
  code: string;
  nom: string;
  telephone: string | null;
  plafondCredit: string | null;
  delaiPaiementJours: number;
  categorieCommercialeId: string;
  actif: boolean;
}

export interface Depot {
  id: string;
  code: string;
  nom: string;
  actif: boolean;
}

export interface Stock {
  produitId: string;
  depotId: string;
  quantitePhysique: string;
  quantiteReservee: string;
  quantiteEnControle: string;
  quantiteBloquee: string;
  quantiteDisponible: string;
  cump: string;
  valeurStock: string;
}

export interface Vente {
  id: string;
  clientId: string;
  numero: string | null;
  statut: string;
  modeReglement: string;
  total: number;
  creeLe: string;
}

export interface Fournisseur {
  id: string;
  code: string;
  nom: string;
  actif: boolean;
}

export interface ModePaiement {
  code: string;
  libelle: string;
  especes: boolean;
  referenceObligatoire: boolean;
  actif: boolean;
}

export interface Achat {
  id: string;
  numero: string | null;
  statut: string;
  total: number;
  nomFournisseur: string | null;
}

export interface LigneAchat {
  id: string;
  produitId: string;
  quantiteCommandee: string;
  quantiteRecue: string;
  prixUnitaire: string;
}

export interface LigneVente {
  id: string;
  produitId: string;
  depotId: string;
  quantiteBase: string;
  net: string;
  quantiteLivree: string;
}

export interface SessionCaisse {
  id: string;
  caisseId: string;
  fondInitial: string;
  ouverteLe: string;
}

export interface ImportFichier {
  id: string;
  typeDonnees: string;
  statut: string;
  valides: number;
  erreurs: number;
  conflits: number;
}

export interface LigneImport {
  numero: number;
  statut: string;
  message: string;
}

export interface SimulationImport {
  id: string;
  typeDonnees: string;
  statut: string;
  valides: number;
  erreurs: number;
  conflits: number;
  lignes: LigneImport[];
}

export interface ExpositionClient {
  clientId: string;
  exposition: string;
  plafond: string;
  avances: string;
}

export interface TrancheEcheancier {
  id: string;
  rang: number;
  dateEcheance: string;
  montant: string;
  montantAjuste: string;
  montantPaye: string;
  restant: string;
  statut: string;
}

export interface Livraison {
  id: string;
  numero: string | null;
  venteId: string;
  quantitesLivrees: Record<string, string>;
}

export interface AnnulationVente {
  venteId: string;
  annulationId: string;
  statut: string;
  montantRembourse: string;
  avoirNumero: string;
}

export interface ClotureReste {
  id: string;
  venteId: string;
  quantiteCloturee: string;
  reductionCreance: string;
  avoirNumero: string;
}

export interface Remboursement {
  id: string;
  clientId: string;
  creditId: string;
  montant: string;
  statut: string;
}

export interface DocumentImpression {
  id?: string;
  numero: string;
  type: string;
  nomClient?: string;
  total?: string;
  duplicata: boolean;
  mention: string;
}

export interface Notification {
  id: string;
  type: string;
  priorite: string;
  typeObjetLie: string | null;
  idObjetLie: string | null;
  creeLe: string;
  luLe: string | null;
  traiteeLe: string | null;
  motifCloture: string | null;
}
