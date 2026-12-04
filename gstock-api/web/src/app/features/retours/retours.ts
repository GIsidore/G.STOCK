import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { messageMetier } from '../../core/errors/api-error';
import { LigneVente, Vente } from '../../core/models/reference.model';
import { ApiService, uuidv7 } from '../../core/services/api.service';

interface Retour {
  id: string;
  numero: string;
  venteId: string;
  valeur: string;
  reductionCreance: string;
  creditId: string;
  creditMontant: string;
  avoirNumero: string;
}

/** Écran Retours : lignes facturées lues au serveur, décision contrôlée, clé de rejeu stable. */
@Component({
  selector: 'app-retours',
  templateUrl: './retours.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class Retours {
  private readonly api = inject(ApiService);
  private cleIdempotence = uuidv7();
  private idBrouillon = uuidv7();

  readonly ventes = signal<Vente[]>([]);
  readonly lignes = signal<LigneVente[]>([]);
  readonly quantites = signal<Partial<Record<string, string>>>({});
  readonly venteId = signal('');
  readonly decision = signal('REMISE_EN_VENTE');
  readonly motif = signal('');
  readonly retour = signal<Retour | null>(null);
  readonly erreur = signal<string | null>(null);

  readonly decisions = [
    { code: 'REMISE_EN_VENTE', libelle: 'Remise en vente' },
    { code: 'DECLASSE', libelle: 'Déclassé' },
    { code: 'ENDOMMAGE', libelle: 'Endommagé' },
    { code: 'PERDU', libelle: 'Perdu' },
  ];

  constructor() {
    this.api.lire<Vente[]>('/v1/sales').subscribe({
      next: (l) => this.ventes.set(l.filter((v) => v.statut === 'VALIDEE')),
    });
  }

  choisirVente(id: string): void {
    this.venteId.set(id);
    this.lignes.set([]);
    this.quantites.set({});
    this.retour.set(null);
    this.erreur.set(null);
    this.cleIdempotence = uuidv7();
    this.idBrouillon = uuidv7();
    if (!id) return;
    this.api.lire<LigneVente[]>(`/v1/sales/${id}/lines`).subscribe({
      next: (lignes) => this.lignes.set(lignes),
      error: (e) => this.erreur.set(messageMetier(e)),
    });
  }

  quantite(ligneId: string, valeur: string): void {
    this.quantites.update((quantites) => ({ ...quantites, [ligneId]: valeur }));
  }

  enregistrer(): void {
    const lignes = Object.fromEntries(
      Object.entries(this.quantites()).filter(([, quantite]) => (quantite ?? '').trim() !== ''),
    );
    if (!this.venteId() || Object.keys(lignes).length === 0) {
      this.erreur.set('Choisissez une vente et indiquez la quantité retournée d’au moins une ligne.');
      return;
    }
    this.erreur.set(null);
    this.api.envoyer<Retour>('/v1/returns', {
      id: this.idBrouillon,
      venteId: this.venteId(),
      lignes,
      decision: this.decision(),
      motif: this.motif() || null,
    }, this.cleIdempotence).subscribe({
      next: (retour) => this.retour.set(retour),
      error: (e) => this.erreur.set(messageMetier(e)),
    });
  }
}
