import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { forkJoin } from 'rxjs';
import { messageMetier } from '../../core/errors/api-error';
import {
  GraphiquesTableauDeBord,
  ResumeTableauDeBord,
} from '../../core/models/tableau-de-bord.model';
import { ApiService } from '../../core/services/api.service';
import { AuthService } from '../../core/services/auth.service';
import { EtatVide } from '../../shared/ui/etat-vide/etat-vide';
import { GraphiqueBarres } from '../../shared/ui/graphique-barres/graphique-barres';
import { GraphiqueRepartition } from '../../shared/ui/graphique-repartition/graphique-repartition';
import { Icon } from '../../shared/ui/icon/icon';

interface Tache {
  libelle: string;
  valeur: string;
  detail: string;
  route: string;
  icone: string;
  ton: 'marine' | 'ambre' | 'rouge';
}

interface Chiffre {
  libelle: string;
  valeur: string;
}

/** Tableau de bord volontairement court : trois actions, deux diagrammes, deux chiffres utiles. */
@Component({
  selector: 'app-tableau-de-bord',
  imports: [RouterLink, Icon, EtatVide, GraphiqueBarres, GraphiqueRepartition],
  templateUrl: './tableau-de-bord.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class TableauDeBord {
  private readonly api = inject(ApiService);
  protected readonly auth = inject(AuthService);

  readonly resume = signal<ResumeTableauDeBord | null>(null);
  readonly graphiques = signal<GraphiquesTableauDeBord | null>(null);
  readonly charge = signal(false);
  readonly erreur = signal<string | null>(null);

  protected readonly aujourdhui = new Intl.DateTimeFormat('fr-FR', {
    weekday: 'long', day: 'numeric', month: 'long', year: 'numeric',
  }).format(new Date());

  protected readonly prenom = computed(() => {
    const nom = this.auth.utilisateur()?.nomComplet?.trim() ?? '';
    return nom ? nom.split(/\s+/)[0] : '';
  });

  protected readonly taches = computed<Tache[]>(() => {
    const resume = this.resume();
    if (!resume) return [];
    const taches: Tache[] = [];
    if (resume.ventesAujourdhui !== undefined) {
      taches.push({
        libelle: 'Vendre', valeur: this.nombre(resume.ventesAujourdhui),
        detail: 'vente(s) validée(s) aujourd’hui', route: '/ventes', icone: 'ventes', ton: 'marine',
      });
    }
    if (resume.paiementsAVerifier !== undefined) {
      taches.push({
        libelle: 'Encaisser', valeur: this.nombre(resume.paiementsAVerifier),
        detail: 'paiement(s) à vérifier', route: '/paiements', icone: 'paiements', ton: 'ambre',
      });
    }
    if (resume.alertesStock !== undefined) {
      taches.push({
        libelle: 'Contrôler le stock', valeur: this.nombre(resume.alertesStock),
        detail: 'rupture(s) de disponible', route: '/stock', icone: 'stock', ton: 'rouge',
      });
    }
    if (taches.length === 0) {
      taches.push({
        libelle: 'Ouvrir les ventes', valeur: '—',
        detail: 'les actions autorisées sont vérifiées par le serveur',
        route: '/ventes', icone: 'ventes', ton: 'marine',
      });
    }
    return taches;
  });

  protected readonly chiffres = computed<Chiffre[]>(() => {
    const resume = this.resume();
    if (!resume) return [];
    const chiffres: Chiffre[] = [];
    if (resume.chiffreAffairesMois !== undefined) {
      chiffres.push({ libelle: 'Chiffre d’affaires du mois', valeur: this.fcfa(resume.chiffreAffairesMois) });
    }
    if (resume.valeurStock !== undefined) {
      chiffres.push({ libelle: 'Valeur du stock', valeur: this.fcfa(resume.valeurStock) });
    }
    return chiffres;
  });

  constructor() {
    this.charger();
  }

  charger(): void {
    this.erreur.set(null);
    forkJoin({
      resume: this.api.lire<ResumeTableauDeBord>('/v1/dashboard/summary'),
      graphiques: this.api.lire<GraphiquesTableauDeBord>('/v1/dashboard/charts'),
    }).subscribe({
      next: ({ resume, graphiques }) => {
        this.resume.set(resume);
        this.graphiques.set(graphiques);
        this.charge.set(true);
      },
      error: (e) => {
        this.erreur.set(messageMetier(e));
        this.charge.set(true);
      },
    });
  }

  protected nombre(valeur: number): string {
    return new Intl.NumberFormat('fr-FR').format(valeur);
  }

  protected fcfa(valeur: string): string {
    return `${new Intl.NumberFormat('fr-FR', { maximumFractionDigits: 0 })
      .format(Number(valeur)).replace(/\u202f|\u00a0/g, ' ')} FCFA`;
  }
}
