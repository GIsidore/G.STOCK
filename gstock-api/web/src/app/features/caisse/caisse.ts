import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { messageMetier } from '../../core/errors/api-error';
import { SessionCaisse } from '../../core/models/reference.model';
import { ApiService } from '../../core/services/api.service';

interface Cloture {
  sessionId: string;
  statut: string;
  ecart: string;
  sauvegardeDeclenchee: string;
}

/** Écran Caisse : la clôture déclenche la sauvegarde automatique côté backend. */
@Component({
  selector: 'app-caisse',
  templateUrl: './caisse.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class Caisse {
  private readonly api = inject(ApiService);

  readonly sessions = signal<SessionCaisse[]>([]);
  readonly sessionId = signal('');
  readonly montantCompte = signal<number | null>(null);
  readonly motifEcart = signal('');
  readonly cloture = signal<Cloture | null>(null);
  readonly erreur = signal<string | null>(null);

  constructor() {
    this.api.lire<SessionCaisse[]>('/v1/cash-sessions/active').subscribe({
      next: (sessions) => {
        this.sessions.set(sessions);
        if (sessions.length > 0) this.sessionId.set(sessions[0].id);
      },
      error: (e) => this.erreur.set(messageMetier(e)),
    });
  }

  cloturer(): void {
    if (!this.sessionId() || this.montantCompte() === null || !this.motifEcart()) {
      this.erreur.set('Choisissez une session, indiquez le montant compté et le motif d’écart.');
      return;
    }
    this.erreur.set(null);
    this.api.envoyer<Cloture>('/v1/cash-sessions/close', {
      sessionId: this.sessionId(),
      montantCompte: this.montantCompte(),
      motifEcart: this.motifEcart(),
    }).subscribe({
      next: (cloture) => {
        this.cloture.set(cloture);
        this.sessions.update((sessions) => sessions.filter((s) => s.id !== cloture.sessionId));
      },
      error: (e) => this.erreur.set(messageMetier(e)),
    });
  }
}
