import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';
import { PointGraphique } from '../../../core/models/tableau-de-bord.model';

interface Barre {
  libelle: string;
  valeur: string;
  x: number;
  y: number;
  hauteur: number;
}

/** Diagramme en barres simple, construit uniquement à partir des points servis par le backend. */
@Component({
  selector: 'app-graphique-barres',
  templateUrl: './graphique-barres.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class GraphiqueBarres {
  readonly titre = input.required<string>();
  readonly points = input.required<PointGraphique[]>();

  readonly vide = computed(() => this.points().every((point) => Number(point.valeur) === 0));
  readonly description = computed(() =>
    this.points().map((point) => `${point.libelle} : ${this.formater(point.valeur)}`).join(', '),
  );

  readonly barres = computed<Barre[]>(() => {
    const points = this.points();
    const maximum = points.reduce((plusGrand, point) => Math.max(plusGrand, Number(point.valeur) || 0), 0);
    const largeur = 700 / Math.max(points.length, 1);
    const largeurBarre = Math.min(56, largeur * 0.56);
    return points.map((point, index) => {
      const nombre = Number(point.valeur) || 0;
      const hauteur = maximum === 0 || nombre === 0 ? 0 : Math.max(10, (nombre / maximum) * 112);
      return {
        libelle: point.libelle,
        valeur: point.valeur,
        x: index * largeur + (largeur - largeurBarre) / 2,
        y: 136 - hauteur,
        hauteur,
      };
    });
  });

  formater(valeur: string): string {
    return new Intl.NumberFormat('fr-FR').format(Number(valeur) || 0);
  }
}
