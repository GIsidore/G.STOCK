import { AuthService } from '../services/auth.service';

interface LienAccueil {
  route: string;
  permissions: readonly string[];
}

const CANDIDATS: readonly LienAccueil[] = [
  { route: '/tableau-de-bord', permissions: ['TABLEAU_BORD_LIRE'] },
  { route: '/ventes', permissions: ['VENTE_CREER'] },
  { route: '/livraisons', permissions: ['LIVRAISON_GERER'] },
  { route: '/retours', permissions: ['RETOUR_CREER'] },
  { route: '/paiements', permissions: ['PAIEMENT_ENCAISSER'] },
  { route: '/caisse', permissions: ['CAISSE_OUVRIR_CLOTURER'] },
  { route: '/credits', permissions: ['CLIENT_GERER', 'VENTE_CREER'] },
  { route: '/remboursements', permissions: ['REMBOURSEMENT_REALISER'] },
  { route: '/achats', permissions: ['ACHAT_GERER'] },
  { route: '/stock', permissions: ['STOCK_LIRE'] },
  { route: '/catalogue', permissions: ['CATALOGUE_LIRE'] },
  { route: '/documents', permissions: ['FACTURE_LIRE', 'LIVRAISON_GERER', 'RETOUR_CREER'] },
  { route: '/rapports', permissions: ['RAPPORT_LIRE', 'IMPORT_EXECUTER'] },
  { route: '/annulations', permissions: ['VENTE_ANNULER', 'LIVRAISON_CLOTURER_RESTE'] },
  { route: '/alertes', permissions: [] },
  { route: '/administration', permissions: ['UTILISATEUR_GERER', 'ROLE_GERER', 'PARAMETRE_MODIFIER', 'AUDIT_LIRE', 'SAUVEGARDE_GERER'] },
];

export function premiereRouteAutorisee(auth: AuthService): string | null {
  for (const candidat of CANDIDATS) {
    if (candidat.permissions.length === 0 || auth.aAuMoinsUnePermission(candidat.permissions)) {
      return candidat.route;
    }
  }
  return null;
}
