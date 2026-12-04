import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { Notification } from '../../core/models/reference.model';
import { ApiService } from '../../core/services/api.service';

/** Écran Alertes : la lecture ne traite pas l'alerte, le traitement est explicite et motivé. */
@Component({
  selector: 'app-notifications',
  templateUrl: './notifications.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class Notifications {
  private readonly api = inject(ApiService);

  readonly alertes = signal<Notification[]>([]);
  readonly erreur = signal<string | null>(null);
  readonly motif = signal('');
  readonly traitementEnCours = signal<string | null>(null);

  constructor() {
    this.charger();
  }

  charger(): void {
    this.api.lire<Notification[]>('/v1/notifications').subscribe({
      next: (liste) => {
        this.alertes.set(liste);
        this.erreur.set(null);
      },
      error: () => this.erreur.set('Les alertes sont indisponibles.'),
    });
  }

  marquerLue(alerte: Notification): void {
    this.api.envoyer<Notification>(`/v1/notifications/${alerte.id}/read`, {}).subscribe({
      next: () => this.charger(),
      error: () => this.erreur.set('Impossible de marquer cette alerte comme lue.'),
    });
  }

  traiter(alerte: Notification): void {
    const motif = this.motif().trim();
    if (!motif) {
      this.erreur.set('Indiquez le motif du traitement.');
      return;
    }
    this.traitementEnCours.set(alerte.id);
    this.api
      .envoyer<Notification>(`/v1/notifications/${alerte.id}/traiter`, { motif })
      .subscribe({
        next: () => {
          this.traitementEnCours.set(null);
          this.motif.set('');
          this.charger();
        },
        error: () => {
          this.traitementEnCours.set(null);
          this.erreur.set('Traitement refusé par le serveur.');
        },
      });
  }

  libelleType(type: string): string {
    return type === 'VENTE_SANS_PAIEMENT' ? 'Vente sans paiement' : type;
  }
}
