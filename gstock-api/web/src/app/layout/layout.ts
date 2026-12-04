import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { NavigationEnd, Router, RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { filter } from 'rxjs';
import { AuthService } from '../core/services/auth.service';
import { PreferencesAffichage } from '../core/services/preferences-affichage';
import { Icon } from '../shared/ui/icon/icon';

interface LienNavigation {
  libelle: string;
  route: string;
  icone: string;
  permissions: readonly string[];
}

interface GroupeNavigation {
  titre: string;
  liens: readonly LienNavigation[];
}

@Component({
  selector: 'app-layout',
  imports: [RouterOutlet, RouterLink, RouterLinkActive, Icon],
  templateUrl: './layout.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class Layout {
  protected readonly auth = inject(AuthService);
  protected readonly affichage = inject(PreferencesAffichage);
  private readonly routeur = inject(Router);

  protected readonly menuOuvert = signal(false);
  protected readonly profilOuvert = signal(false);
  protected readonly affichageOuvert = signal(false);
  protected readonly titreCourant = signal('Tableau de bord');

  protected readonly initiales = computed(() => {
    const nom = this.auth.utilisateur()?.nomComplet ?? '';
    return (
      nom
        .split(/\s+/)
        .filter(Boolean)
        .slice(0, 2)
        .map((mot) => mot[0]?.toUpperCase() ?? '')
        .join('') || 'GS'
    );
  });

  private readonly groupesDefaut: readonly GroupeNavigation[] = [
    {
      titre: 'Accueil',
      liens: [
        { libelle: 'Tableau de bord', route: '/tableau-de-bord', icone: 'tableau', permissions: [] },
        { libelle: 'Alertes', route: '/alertes', icone: 'notifications', permissions: [] },
      ],
    },
    {
      titre: 'Vendre et livrer',
      liens: [
        { libelle: 'Nouvelle vente', route: '/ventes', icone: 'ventes', permissions: ['VENTE_CREER'] },
        { libelle: 'Livraisons', route: '/livraisons', icone: 'livraison', permissions: ['LIVRAISON_GERER'] },
        { libelle: 'Retours', route: '/retours', icone: 'retours', permissions: ['RETOUR_CREER'] },
      ],
    },
    {
      titre: 'Argent',
      liens: [
        { libelle: 'Encaissements', route: '/paiements', icone: 'paiements', permissions: ['PAIEMENT_ENCAISSER'] },
        { libelle: 'Caisse', route: '/caisse', icone: 'caisse', permissions: ['CAISSE_OUVRIR_CLOTURER'] },
        { libelle: 'Crédit clients', route: '/credits', icone: 'credit', permissions: ['CLIENT_GERER', 'VENTE_CREER'] },
        { libelle: 'Remboursements', route: '/remboursements', icone: 'remboursement', permissions: ['REMBOURSEMENT_REALISER'] },
      ],
    },
    {
      titre: 'Achats et stock',
      liens: [
        { libelle: 'Achats', route: '/achats', icone: 'achats', permissions: ['ACHAT_GERER'] },
        { libelle: 'Stock', route: '/stock', icone: 'stock', permissions: ['STOCK_LIRE'] },
        { libelle: 'Articles', route: '/catalogue', icone: 'catalogue', permissions: ['CATALOGUE_LIRE'] },
      ],
    },
    {
      titre: 'Outils',
      liens: [
        { libelle: 'Documents', route: '/documents', icone: 'document', permissions: ['FACTURE_LIRE', 'LIVRAISON_GERER', 'RETOUR_CREER'] },
        { libelle: 'Rapports et imports', route: '/rapports', icone: 'rapports', permissions: ['RAPPORT_LIRE', 'IMPORT_EXECUTER'] },
        { libelle: 'Annulations', route: '/annulations', icone: 'annulation', permissions: ['VENTE_ANNULER', 'LIVRAISON_CLOTURER_RESTE'] },
        { libelle: 'Réglages', route: '/administration', icone: 'administration', permissions: ['UTILISATEUR_GERER', 'ROLE_GERER', 'PARAMETRE_MODIFIER', 'AUDIT_LIRE', 'SAUVEGARDE_GERER'] },
      ],
    },
  ];

  protected readonly groupes = computed<readonly GroupeNavigation[]>(() => {
    return this.groupesDefaut
      .map((groupe) => ({
        ...groupe,
        liens: groupe.liens.filter((lien) => {
          if (!lien.permissions || lien.permissions.length === 0) return true;
          return this.auth.aAuMoinsUnePermission(lien.permissions);
        }),
      }))
      .filter((groupe) => groupe.liens.length > 0);
  });

  constructor() {
    this.routeur.events
      .pipe(filter((evenement): evenement is NavigationEnd => evenement instanceof NavigationEnd))
      .subscribe(() => this.titreCourant.set(this.lireTitre()));
  }

  private lireTitre(): string {
    let route = this.routeur.routerState.snapshot.root;
    while (route.firstChild) route = route.firstChild;
    return (route.data['titre'] as string | undefined) ?? 'Espace de travail';
  }

  protected fermerMenus(): void {
    this.menuOuvert.set(false);
    this.profilOuvert.set(false);
    this.affichageOuvert.set(false);
  }

  protected basculerAffichage(): void {
    this.affichageOuvert.update((ouvert) => !ouvert);
    this.profilOuvert.set(false);
  }

  protected basculerContraste(): void {
    this.affichage.basculerContraste();
  }

  protected basculerTexte(): void {
    this.affichage.basculerTexte();
  }

  protected deconnexion(): void {
    this.auth.deconnexion().subscribe(() => {
      this.fermerMenus();
      void this.routeur.navigate(['/connexion']);
    });
  }
}
