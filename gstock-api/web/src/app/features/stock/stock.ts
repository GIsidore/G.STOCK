import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { Depot, Produit, Stock } from '../../core/models/reference.model';
import { ApiService } from '../../core/services/api.service';

/** Écran Stock : disponible = physique − réservé − en contrôle − bloqué, calculé par le backend. */
@Component({
  selector: 'app-stock',
  templateUrl: './stock.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class StockEcran {
  private readonly api = inject(ApiService);

  readonly produits = signal<Produit[]>([]);
  readonly depots = signal<Depot[]>([]);
  readonly produitId = signal('');
  readonly depotId = signal('');
  readonly stock = signal<Stock | null>(null);
  readonly erreur = signal<string | null>(null);

  constructor() {
    this.api.lire<Produit[]>('/v1/products').subscribe({
      next: (liste) => this.produits.set(liste.filter((p) => p.type === 'STOCKABLE')),
      error: () => this.erreur.set('Le catalogue est indisponible.'),
    });
    this.api.lire<Depot[]>('/v1/depots').subscribe({
      next: (liste) => this.depots.set(liste.filter((d) => d.actif)),
      error: () => this.erreur.set('La liste des dépôts est indisponible.'),
    });
  }

  consulter(): void {
    const produitId = this.produitId();
    const depotId = this.depotId();
    if (!produitId || !depotId) {
      this.erreur.set('Sélectionnez un produit et un dépôt.');
      return;
    }
    this.erreur.set(null);
    this.stock.set(null);
    this.api
      .lire<Stock>(`/v1/stock?produitId=${produitId}&depotId=${depotId}`)
      .subscribe({
        next: (stock) => this.stock.set(stock),
        error: () => this.erreur.set('Impossible de lire ce stock. Vérifiez le périmètre du dépôt.'),
      });
  }
}
