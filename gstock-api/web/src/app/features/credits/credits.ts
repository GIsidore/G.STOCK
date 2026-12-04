import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { messageMetier } from '../../core/errors/api-error';
import {
  Client,
  ExpositionClient,
  TrancheEcheancier,
  Vente,
} from '../../core/models/reference.model';
import { ApiService } from '../../core/services/api.service';
import { Badge } from '../../shared/ui/badge/badge';
import { EtatVide } from '../../shared/ui/etat-vide/etat-vide';
import { PageHeader } from '../../shared/ui/page-header/page-header';

/** Écran Crédit : exposition calculée par le serveur et échéancier non recalculé côté client. */
@Component({
  selector: 'app-credits',
  templateUrl: './credits.html',
  imports: [PageHeader, Badge, EtatVide],
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class Credits {
  private readonly api = inject(ApiService);

  readonly clients = signal<Client[]>([]);
  readonly ventes = signal<Vente[]>([]);
  readonly clientId = signal('');
  readonly venteId = signal('');
  readonly exposition = signal<ExpositionClient | null>(null);
  readonly tranches = signal<TrancheEcheancier[]>([]);
  readonly erreur = signal<string | null>(null);

  readonly tauxExposition = computed(() => {
    const exposition = this.exposition();
    if (!exposition) return 0;
    const plafond = Number(exposition.plafond);
    if (!Number.isFinite(plafond) || plafond <= 0) return 0;
    return Math.min(100, Math.max(0, Math.round((Number(exposition.exposition) / plafond) * 100)));
  });

  constructor() {
    this.api.lire<Client[]>('/v1/clients').subscribe({
      next: (clients) => this.clients.set(clients),
      error: (e) => this.erreur.set(messageMetier(e)),
    });
    this.api.lire<Vente[]>('/v1/sales').subscribe({
      next: (ventes) => this.ventes.set(ventes.filter((vente) => vente.modeReglement !== 'COMPTANT')),
      error: (e) => this.erreur.set(messageMetier(e)),
    });
  }

  choisirClient(id: string): void {
    this.clientId.set(id);
    this.exposition.set(null);
    this.erreur.set(null);
    if (!id) return;
    this.api.lire<ExpositionClient>(`/v1/clients/${id}/exposition`).subscribe({
      next: (exposition) => this.exposition.set(exposition),
      error: (e) => this.erreur.set(messageMetier(e)),
    });
  }

  choisirVente(id: string): void {
    this.venteId.set(id);
    this.tranches.set([]);
    this.erreur.set(null);
    if (!id) return;
    this.api.lire<TrancheEcheancier[]>(`/v1/sales/${id}/installments`).subscribe({
      next: (tranches) => this.tranches.set(tranches),
      error: (e) => this.erreur.set(messageMetier(e)),
    });
  }
}
