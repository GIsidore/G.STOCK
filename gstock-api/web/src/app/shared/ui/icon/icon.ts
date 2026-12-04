import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';

/** Icônes vectorielles locales : aucun emoji, aucune dépendance d'icônes à télécharger. */
@Component({
  selector: 'app-icon',
  template: `
    <svg
      xmlns="http://www.w3.org/2000/svg"
      viewBox="0 0 24 24"
      fill="none"
      stroke="currentColor"
      stroke-width="1.8"
      stroke-linecap="round"
      stroke-linejoin="round"
      class="size-5 shrink-0"
      aria-hidden="true"
    >
      <path [attr.d]="chemin()" />
    </svg>
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class Icon {
  readonly nom = input.required<string>();

  private readonly chemins: Readonly<Record<string, string>> = {
    tableau: 'M3 3h7v7H3zM14 3h7v7h-7zM14 14h7v7h-7zM3 14h7v7H3z',
    catalogue: 'M21 8 12 3 3 8v8l9 5 9-5V8zM3 8l9 5 9-5M12 13v8',
    stock: 'M3 7h18v13H3zM3 7l2-4h14l2 4M9 11h6M9 15h6',
    achats: 'M3 4h2l2.4 11h9.8L20 7H6M10 21a1 1 0 1 0 0-2 1 1 0 0 0 0 2zM18 21a1 1 0 1 0 0-2 1 1 0 0 0 0 2z',
    ventes: 'M6 8h12l1 13H5L6 8zM9 8V6a3 3 0 0 1 6 0v2',
    paiements: 'M3 7h15a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V7zM3 7V5a2 2 0 0 1 2-2h12M16 13h3',
    retours: 'M3 12a9 9 0 1 0 3-6.7M3 4v5h5',
    rapports: 'M14 3H6a2 2 0 0 0-2 2v14a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V9zM14 3v6h6M8 17v-3M12 17v-6M16 17v-4',
    administration: 'M12 15a3 3 0 1 0 0-6 3 3 0 0 0 0 6zM19 12l2-1-2-4-2 1-2-1-1-2h-4l-1 2-2 1-2-1-2 4 2 1v2l-2 1 2 4 2-1 2 1 1 2h4l1-2 2-1 2 1 2-4-2-1v-2z',
    deconnexion: 'M10 4H5a2 2 0 0 0-2 2v12a2 2 0 0 0 2 2h5M14 8l4 4-4 4M18 12H9',
    menu: 'M4 6h16M4 12h16M4 18h16',
    fermer: 'M6 6l12 12M18 6 6 18',
    utilisateur: 'M12 12a4 4 0 1 0 0-8 4 4 0 0 0 0 8zM4 21a8 8 0 0 1 16 0',
    fleche: 'M9 6l6 6-6 6',
    notifications: 'M18 8a6 6 0 0 0-12 0c0 7-3 7-3 9h18c0-2-3-2-3-9zM10 21h4',
    caisse: 'M4 6h16v12H4zM4 10h16M8 14h4',
    livraison: 'M3 6h11v11H3zM14 9h4l3 3v5h-7zM7 20a1.5 1.5 0 1 0 0-3 1.5 1.5 0 0 0 0 3zM18 20a1.5 1.5 0 1 0 0-3 1.5 1.5 0 0 0 0 3z',
    credit: 'M3 7h18v10H3zM3 10h18M7 14h4',
    remboursement: 'M12 5v14M17 9c0-2-2-3-5-3s-5 1-5 3 2 3 5 3 5 1 5 3-2 3-5 3-5-1-5-3',
    annulation: 'M12 3a9 9 0 1 0 0 18 9 9 0 0 0 0-18zM8 8l8 8M16 8l-8 8',
    document: 'M7 3h7l5 5v13H7zM14 3v5h5M10 13h6M10 17h6',
    contraste: 'M12 3a9 9 0 1 0 0 18V3zM12 3a9 9 0 0 1 0 18',
    texte: 'M4 6h16M4 12h12M4 18h16',
    oeil: 'M2 12s4-6 10-6 10 6 10 6-4 6-10 6-10-6-10-6zM12 15a3 3 0 1 0 0-6 3 3 0 0 0 0 6z',
    point: 'M12 12h.01',
  };

  readonly chemin = computed(() => this.chemins[this.nom()] ?? this.chemins['point']);
}
