import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { messageMetier } from '../../core/errors/api-error';
import { ModePaiement, Vente } from '../../core/models/reference.model';
import { ApiService, uuidv7 } from '../../core/services/api.service';

interface Paiement {
  id: string;
  modePaiementCode: string;
  statutVerification: string;
  montantRecu: string;
  montantImpute: string;
  montantRendu: string;
  montantAvance: string;
}

/** Écran Encaissements : le client est lu sur la vente, jamais saisi ni deviné. */
@Component({
  selector: 'app-paiements',
  templateUrl: './paiements.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class Paiements {
  private readonly api = inject(ApiService);

  readonly ventes = signal<Vente[]>([]);
  readonly modesPaiement = signal<ModePaiement[]>([]);
  readonly venteId = signal('');
  readonly modePaiementCode = signal('');
  readonly montantRecu = signal('');
  readonly operateur = signal('');
  readonly reference = signal('');
  readonly paiement = signal<Paiement | null>(null);
  readonly erreur = signal<string | null>(null);

  constructor() {
    this.api.lire<Vente[]>('/v1/sales').subscribe({ next: (l) => this.ventes.set(l) });
    this.api.lire<ModePaiement[]>('/v1/payment-methods').subscribe({ next: (l) => this.modesPaiement.set(l) });
  }

  enregistrer(): void {
    const vente = this.ventes().find((v) => v.id === this.venteId());
    if (!vente || !this.modePaiementCode() || !this.montantRecu()) {
      this.erreur.set('Choisissez une vente, un mode de paiement et indiquez le montant reçu.');
      return;
    }
    this.erreur.set(null);
    this.api.envoyer<Paiement>('/v1/payments', {
      id: uuidv7(),
      clientId: vente.clientId,
      venteId: vente.id,
      modePaiementCode: this.modePaiementCode(),
      montantRecu: this.montantRecu(),
      operateur: this.operateur() || null,
      reference: this.reference() || null,
    }).subscribe({
      next: (paiement) => this.paiement.set(paiement),
      error: (e) => this.erreur.set(messageMetier(e)),
    });
  }
}
