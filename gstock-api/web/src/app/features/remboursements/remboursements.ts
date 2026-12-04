import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { messageMetier } from '../../core/errors/api-error';
import { Client, ModePaiement, Remboursement, SessionCaisse } from '../../core/models/reference.model';
import { ApiService, uuidv7 } from '../../core/services/api.service';
import { Badge } from '../../shared/ui/badge/badge';
import { PageHeader } from '../../shared/ui/page-header/page-header';

/** Écran Remboursements : tout décaissement consomme un crédit client identifié. */
@Component({
  selector: 'app-remboursements',
  templateUrl: './remboursements.html',
  imports: [PageHeader, Badge],
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class Remboursements {
  private readonly api = inject(ApiService);
  private cleIdempotence = uuidv7();

  readonly clients = signal<Client[]>([]);
  readonly modesPaiement = signal<ModePaiement[]>([]);
  readonly sessions = signal<SessionCaisse[]>([]);
  readonly clientId = signal('');
  readonly modePaiementCode = signal('');
  readonly montant = signal('');
  readonly motif = signal('');
  readonly sessionCaisseId = signal('');
  readonly approbateurId = signal('');
  readonly motifAutorisation = signal('');
  readonly resultat = signal<Remboursement | null>(null);
  readonly erreur = signal<string | null>(null);

  readonly especes = computed(() => this.modesPaiement().find((m) => m.code === this.modePaiementCode())?.especes ?? false);

  constructor() {
    this.api.lire<Client[]>('/v1/clients').subscribe({
      next: (clients) => this.clients.set(clients),
      error: (e) => this.erreur.set(messageMetier(e)),
    });
    this.api.lire<ModePaiement[]>('/v1/payment-methods').subscribe({
      next: (modes) => this.modesPaiement.set(modes),
      error: (e) => this.erreur.set(messageMetier(e)),
    });
    this.api.lire<SessionCaisse[]>('/v1/cash-sessions/active').subscribe({
      next: (sessions) => {
        this.sessions.set(sessions);
        if (sessions.length > 0) this.sessionCaisseId.set(sessions[0].id);
      },
      error: (e) => this.erreur.set(messageMetier(e)),
    });
  }

  rembourser(): void {
    if (!this.clientId() || !this.modePaiementCode() || !this.montant()) {
      this.erreur.set('Choisissez un client, un mode de paiement et indiquez le montant.');
      return;
    }
    this.erreur.set(null);
    const autorisation = this.approbateurId()
      ? { approbateurId: this.approbateurId(), motifAutorisation: this.motifAutorisation() || null }
      : {};
    this.api.envoyer<Remboursement>('/v1/refunds', {
      id: uuidv7(),
      clientId: this.clientId(),
      montant: this.montant(),
      modePaiementCode: this.modePaiementCode(),
      motif: this.motif() || null,
      ...(this.especes() && this.sessionCaisseId() ? { sessionCaisseId: this.sessionCaisseId() } : {}),
      ...autorisation,
    }, this.cleIdempotence).subscribe({
      next: (resultat) => {
        this.resultat.set(resultat);
        this.cleIdempotence = uuidv7();
      },
      error: (e) => this.erreur.set(messageMetier(e)),
    });
  }
}
