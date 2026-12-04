import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { messageMetier } from '../../core/errors/api-error';
import { ImportFichier, SimulationImport } from '../../core/models/reference.model';
import { ApiService } from '../../core/services/api.service';

interface Confirmation {
  id: string;
  statut: string;
  importes: number;
  ignores: number;
}

/** Écran Rapports et imports : export périmétré, simulation obligatoire puis confirmation. */
@Component({
  selector: 'app-rapports',
  templateUrl: './rapports.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class Rapports {
  private readonly api = inject(ApiService);

  readonly typeDonnees = signal('PRODUIT');
  readonly nomFichier = signal('');
  readonly contenu = signal('');
  readonly csv = signal<string | null>(null);
  readonly fichier = signal<ImportFichier | null>(null);
  readonly simulation = signal<SimulationImport | null>(null);
  readonly confirmation = signal<Confirmation | null>(null);
  readonly erreur = signal<string | null>(null);

  exporter(): void {
    this.erreur.set(null);
    this.api.lireTexte('/v1/reports/ventes/export?format=csv').subscribe({
      next: (csv) => {
        this.csv.set(csv);
        this.telecharger(csv);
      },
      error: (e) => this.erreur.set(messageMetier(e)),
    });
  }

  private telecharger(csv: string): void {
    if (typeof URL.createObjectURL !== 'function') return;
    const url = URL.createObjectURL(new Blob([csv], { type: 'text/csv;charset=utf-8' }));
    const lien = document.createElement('a');
    lien.href = url;
    lien.download = 'ventes.csv';
    lien.click();
    URL.revokeObjectURL(url);
  }

  preparer(): void {
    if (!this.nomFichier() || !this.contenu()) {
      this.erreur.set('Indiquez un nom de fichier et son contenu.');
      return;
    }
    this.erreur.set(null);
    this.simulation.set(null);
    this.confirmation.set(null);
    this.api.envoyer<ImportFichier>('/v1/imports', {
      typeDonnees: this.typeDonnees(),
      nomFichier: this.nomFichier(),
      contenu: this.contenu(),
    }).subscribe({
      next: (fichier) => this.fichier.set(fichier),
      error: (e) => this.erreur.set(messageMetier(e)),
    });
  }

  simuler(): void {
    const fichier = this.fichier();
    if (!fichier) return;
    this.erreur.set(null);
    this.api.envoyer<SimulationImport>(`/v1/imports/${fichier.id}/simulate`, {}).subscribe({
      next: (simulation) => this.simulation.set(simulation),
      error: (e) => this.erreur.set(messageMetier(e)),
    });
  }

  confirmer(): void {
    const fichier = this.fichier();
    if (!fichier || !this.simulation()) return;
    this.erreur.set(null);
    this.api.envoyer<Confirmation>(`/v1/imports/${fichier.id}/confirm`, {}).subscribe({
      next: (confirmation) => this.confirmation.set(confirmation),
      error: (e) => this.erreur.set(messageMetier(e)),
    });
  }
}
