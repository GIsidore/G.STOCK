import { Routes } from '@angular/router';
import { authGuard } from './core/guards/auth.guard';
import { permissionGuard } from './core/guards/permission.guard';
import { accueilRedirectionGuard } from './features/accueil-redirection';

export const routes: Routes = [
  {
    path: 'connexion',
    title: 'Connexion — G.STOCK',
    loadComponent: () => import('./features/auth/login').then((m) => m.Login),
  },
  {
    path: '',
    canActivate: [authGuard],
    loadComponent: () => import('./layout/layout').then((m) => m.Layout),
    children: [
      { path: '', pathMatch: 'full', redirectTo: 'tableau-de-bord' },
      {
        path: 'tableau-de-bord',
        title: 'Tableau de bord — G.STOCK',
        loadComponent: () =>
          import('./features/tableau-de-bord/tableau-de-bord').then((m) => m.TableauDeBord),
      },
      {
        path: 'catalogue',
        title: 'Catalogue — G.STOCK',
        canActivate: [permissionGuard('CATALOGUE_LIRE')],
        loadComponent: () => import('./features/catalogue/catalogue').then((m) => m.Catalogue),
      },
      {
        path: 'stock',
        title: 'Stock — G.STOCK',
        canActivate: [permissionGuard('STOCK_LIRE')],
        loadComponent: () => import('./features/stock/stock').then((m) => m.StockEcran),
      },
      {
        path: 'achats',
        title: 'Achats — G.STOCK',
        canActivate: [permissionGuard('ACHAT_GERER')],
        loadComponent: () => import('./features/achats/achats').then((m) => m.Achats),
      },
      {
        path: 'ventes',
        title: 'Ventes — G.STOCK',
        canActivate: [permissionGuard('VENTE_CREER')],
        loadComponent: () => import('./features/ventes/ventes').then((m) => m.Ventes),
      },
      {
        path: 'livraisons',
        title: 'Livraisons — G.STOCK',
        canActivate: [permissionGuard('LIVRAISON_GERER')],
        loadComponent: () => import('./features/livraisons/livraisons').then((m) => m.Livraisons),
      },
      {
        path: 'paiements',
        title: 'Encaissements — G.STOCK',
        canActivate: [permissionGuard('PAIEMENT_ENCAISSER')],
        loadComponent: () => import('./features/paiements/paiements').then((m) => m.Paiements),
      },
      {
        path: 'caisse',
        title: 'Caisse — G.STOCK',
        canActivate: [permissionGuard('CAISSE_OUVRIR_CLOTURER')],
        loadComponent: () => import('./features/caisse/caisse').then((m) => m.Caisse),
      },
      {
        path: 'credits',
        title: 'Crédit et échéanciers — G.STOCK',
        canActivate: [permissionGuard('CLIENT_GERER', 'VENTE_CREER')],
        loadComponent: () => import('./features/credits/credits').then((m) => m.Credits),
      },
      {
        path: 'retours',
        title: 'Retours et avoirs — G.STOCK',
        canActivate: [permissionGuard('RETOUR_CREER')],
        loadComponent: () => import('./features/retours/retours').then((m) => m.Retours),
      },
      {
        path: 'remboursements',
        title: 'Remboursements — G.STOCK',
        canActivate: [permissionGuard('REMBOURSEMENT_REALISER')],
        loadComponent: () =>
          import('./features/remboursements/remboursements').then((m) => m.Remboursements),
      },
      {
        path: 'annulations',
        title: 'Annulations et clôtures — G.STOCK',
        canActivate: [permissionGuard('VENTE_ANNULER', 'LIVRAISON_CLOTURER_RESTE')],
        loadComponent: () => import('./features/annulations/annulations').then((m) => m.Annulations),
      },
      {
        path: 'documents',
        title: 'Documents — G.STOCK',
        canActivate: [permissionGuard('FACTURE_LIRE', 'LIVRAISON_GERER', 'RETOUR_CREER')],
        loadComponent: () => import('./features/documents/documents').then((m) => m.Documents),
      },
      {
        path: 'rapports',
        title: 'Rapports et imports — G.STOCK',
        canActivate: [permissionGuard('RAPPORT_LIRE', 'IMPORT_EXECUTER')],
        loadComponent: () => import('./features/rapports/rapports').then((m) => m.Rapports),
      },
      {
        path: 'alertes',
        title: 'Alertes — G.STOCK',
        loadComponent: () => import('./features/notifications/notifications').then((m) => m.Notifications),
      },
      {
        path: 'administration',
        title: 'Administration — G.STOCK',
        canActivate: [permissionGuard('UTILISATEUR_GERER', 'ROLE_GERER', 'PARAMETRE_MODIFIER', 'AUDIT_LIRE', 'SAUVEGARDE_GERER')],
        loadComponent: () =>
          import('./features/administration/administration').then((m) => m.Administration),
        data: {
          titre: 'Administration',
          description: 'Utilisateurs, rôles, paramètres historisés, journal d’audit et sauvegardes.',
        },
      },
    ],
  },
  {
    path: 'interdit',
    title: 'Accès refusé — G.STOCK',
    loadComponent: () => import('./features/systeme/page-systeme').then((m) => m.PageSysteme),
    data: {
      titre: 'Accès refusé',
      message: "Vous n'avez pas le droit d'ouvrir cette page.",
    },
  },
  {
    path: '**',
    title: 'Page introuvable — G.STOCK',
    loadComponent: () => import('./features/systeme/page-systeme').then((m) => m.PageSysteme),
    data: {
      titre: 'Page introuvable',
      message: "L'adresse demandée ne correspond à aucun écran.",
    },
  },
];
