import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';
import { PointGraphique } from '../../../core/models/tableau-de-bord.model';

interface Part {
  libelle: string;
  valeur: string;
  pourcentage: number;
  debut: number;
  fin: number;
  couleur: string;
}

const COULEURS = ['#147765', '#1c3c8a', '#175cd3', '#3fb39f', '#b54708', '#667085'];

/** Répartition en anneau : les parts et les libellés proviennent uniquement du backend. */
@Component({
  selector: 'app-graphique-repartition',
  templateUrl: './graphique-repartition.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class GraphiqueRepartition {
  readonly titre = input.required<string>();
  readonly points = input.required<PointGraphique[]>();

  readonly vide = computed(() => this.total() === 0);

  readonly total = computed(() =>
    this.points().reduce((somme, point) => somme + Math.max(0, Number(point.valeur) || 0), 0),
  );

  readonly description = computed(() =>
    this.points()
      .map((point) => `${point.libelle} : ${this.formater(point.valeur)} FCFA`)
      .join(', '),
  );

  readonly parts = computed<Part[]>(() => {
    const total = this.total();
    const points = this.points();
    let cumul = 0;
    return points.map((point, index) => {
      const valeur = Math.max(0, Number(point.valeur) || 0);
      const pourcentage = total === 0 ? 0 : (valeur / total) * 100;
      const debut = cumul;
      cumul += pourcentage;
      return {
        libelle: point.libelle,
        valeur: point.valeur,
        pourcentage,
        debut,
        fin: index === points.length - 1 ? 100 : cumul,
        couleur: COULEURS[index % COULEURS.length],
      };
    });
  });

  readonly fond = computed(() => {
    const parts = this.parts().filter((part) => part.fin > part.debut);
    return parts.length === 0
      ? '#e2e8f0'
      : `conic-gradient(${parts
          .map((part) => `${part.couleur} ${part.debut}% ${part.fin}%`)
          .join(', ')})`;
  });

  formater(valeur: string): string {
    return new Intl.NumberFormat('fr-FR', { maximumFractionDigits: 0 }).format(Number(valeur) || 0);
  }

  pourcentage(part: Part): string {
    return new Intl.NumberFormat('fr-FR', { maximumFractionDigits: 0 }).format(part.pourcentage);
  }
}
